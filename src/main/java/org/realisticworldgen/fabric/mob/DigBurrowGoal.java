package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Fallable;
import net.minecraft.world.level.block.state.BlockState;

import org.realisticworldgen.fabric.fauna.BigFaunaCall;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Predicate;

/** R318, R329, R366. DIGGING A REAL BURROW, AND LEAVING IT BEHIND.
 *
 *  {@link BurrowGoal} is the other kind of burrowing and the two must not be confused: that one has the animal SINK
 *  into the block it stands on and leaves the terrain alone, which is right for a crab in wet sand because a beach
 *  full of permanent holes would be absurd. This one digs a hole that STAYS, because R318's last clause is that "its
 *  abandoned burrows are shelter for other animals", and a burrow that vanished when its owner left could shelter
 *  nothing.
 *
 *  <h2>The shape it digs</h2>
 *  A sloping tunnel two blocks long into a bank or a rise, and a chamber at the end of it: air under a roof, with
 *  earth on every side. That is chosen deliberately to be exactly what {@link DenGoal#isDen} already accepts -- air to
 *  lie in, something solid over it, dark, and dirt or rock round it -- so the shelter clause needs NO new registry,
 *  no list of burrows to persist, and no second idea of what a den is. A badger, a fox or a bear looking for
 *  somewhere to lie up walks into a pangolin's old burrow and finds it a den by the rule it already used, and a
 *  player who finds a hole in a bank can crawl in out of the night. R302 asks that where two animals of this mod
 *  meet, the meeting is written once; this is that, written as a shape in the ground rather than as a hook.
 *
 *  <h2>It digs DOWN into a rise, not into the flat</h2>
 *  The mouth is looked for on ground that has solid earth behind it and above the chamber, so a burrow goes into a
 *  bank, a terrace lip or the side of a rise. Dug into a flat, the chamber would be roofed by one block of soil and
 *  the first rain of blocks above it would fall in; more to the point it would read as a pit somebody made rather
 *  than as a hole an animal went into.
 *
 *  <h2>Cheap</h2>
 *  One bounded shell search at most every {@link #LOOK_EVERY} ticks, then a counter and at most five block writes.
 *  An animal that already HAS a burrow within reach goes back to it and digs nothing, which is the common case.
 *
 *  <h2>Two shapes, and a gate (MF-B7)</h2>
 *  {@link Shape#PANGOLIN} is everything above, bit for bit: the pangolin's six-argument constructor builds it. {@link Shape#TORTOISE}
 *  is three cells in a line and ONE high (a .25-tall body fits), under a firm roof that cannot fall in: the desert tortoise's
 *  burrow, which is lizard cover because every cell has a roof ({@code LizardMoves.isCover}). A {@link Site} is the gate a
 *  caller can add for a dig that must ask the world first ({@code NaturalSite}: mobGriefing, natural blocks, caps) and book
 *  its cuts for a revert ({@code SiteLedger}); the pangolin passes none.
 *
 *  <p>The finder and the shapes are PURE over a block reader ({@link #plan}), so a test drives them on a fake bank. */
public final class DigBurrowGoal extends Goal {
    /** How often it may look for somewhere to dig, how far it looks, and how close it works. */
    public static final int LOOK_EVERY=600,RANGE=14,REACH=2;
    /** How long the digging takes, per block. */
    public static final int DIG_TICKS=45;
    /** How far a kept burrow may be before the animal digs a new one rather than walking back. */
    public static final int KEEP_RANGE=64;
    /** How much earth has to be over a chamber for its roof to be a roof. */
    public static final int ROOF=3;

    private final PathfinderMob mob;
    private final MobBehaviour.Busy busy;
    private final MobBehaviour.Keeps keeps;
    private final double speed;
    private final java.util.function.BooleanSupplier wanted;
    private final Predicate<BlockState> diggable;
    private final Shape shape;
    private final Site site;
    private BlockPos mouth,chamber;
    private Direction into;
    private List<BlockPos> cells;
    private int look,timer,cut,walked;
    private boolean begun;

    /** The pangolin's burrow: four cells, no gate. Unchanged by MF-B7. */
    public DigBurrowGoal(PathfinderMob mob,MobBehaviour.Busy busy,MobBehaviour.Keeps keeps,double speed,
            java.util.function.BooleanSupplier wanted,Predicate<BlockState> diggable) {
        this(mob,busy,keeps,speed,wanted,diggable,Shape.PANGOLIN,null);
    }
    /** MF-B7. A burrow of the given shape, asking {@code site} (may be null) before its first cut and after each. */
    public DigBurrowGoal(PathfinderMob mob,MobBehaviour.Busy busy,MobBehaviour.Keeps keeps,double speed,
            java.util.function.BooleanSupplier wanted,Predicate<BlockState> diggable,Shape shape,Site site) {
        this.mob=mob;this.busy=busy;this.keeps=keeps;this.speed=speed;this.wanted=wanted;this.diggable=diggable;
        this.shape=shape;this.site=site;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
    }

    /** What a burrow is made of: the cells cut, in order, and the rules of where one fits. */
    public enum Shape {
        /** Mouth, tunnel, chamber and the block over the chamber's floor, so an animal has room to turn round. */
        PANGOLIN(4),
        /** Mouth, tunnel, chamber: three cells in a line, one high, each under a firm roof that does not fall. */
        TORTOISE(3),
        /** A chamber that another occupant can recognize once the digger vacates it. */
        AARDVARK(3);
        /** How many blocks are cut. */
        public final int count;
        Shape(int count) {this.count=count;}

        SoundEvent cutSound() {
            return this==AARDVARK ? BigFaunaCall.AARDVARK_SCRAPE.event()
                    : SoundEvents.ROOTED_DIRT.breakSound().orElseThrow().value();
        }

        /** The cells in the order they are cut. */
        public List<BlockPos> cells(BlockPos mouth,Direction into) {
            var tunnel=mouth.relative(into);
            var chamber=tunnel.relative(into);
            var out=new ArrayList<BlockPos>(count);
            out.add(mouth);out.add(tunnel);out.add(chamber);
            if(this==PANGOLIN) out.add(chamber.above());
            return out;
        }
        /** Whether a burrow of this shape fits with its mouth at {@code mouth} and its tunnel going {@code into}: the
         *  caller has already tested that the mouth itself is {@code diggable} and that there is standing room in front. */
        public boolean fits(Function<BlockPos,BlockState> at,Predicate<BlockState> diggable,BlockPos mouth,Direction into) {
            var tunnel=mouth.relative(into);
            var room=tunnel.relative(into);
            if(!diggable.test(at.apply(tunnel))||!diggable.test(at.apply(room))) return false;
            if(this==PANGOLIN) {
                if(!diggable.test(at.apply(room.above()))) return false;
                return roofed(at,room);
            }
            // The tortoise: a floor under every cell, a roof over every cell that cannot fall in, and two solid blocks over the chamber.
            for(var cell:cells(mouth,into)) {
                if(!at.apply(cell.below()).isSolid()||!at.apply(cell.below()).getFluidState().isEmpty()) return false;
                var roof=at.apply(cell.above());
                if(!roof.isSolid()||falls(roof)) return false;
            }
            if(this==AARDVARK) {
                if(!at.apply(room.relative(into)).isSolid())return false;
                for(var cell:cells(mouth,into)) {
                    if(!at.apply(cell.relative(into.getClockWise())).isSolid()
                            ||!at.apply(cell.relative(into.getCounterClockWise())).isSolid())return false;
                }
            }
            return at.apply(room.above(2)).isSolid();
        }
        /** Whether a kept burrow of this shape is still open at {@code pos} (its chamber). */
        public boolean open(Function<BlockPos,BlockState> at,BlockPos pos) {
            if(this==PANGOLIN) return at.apply(pos).isAir()&&at.apply(pos.above()).isAir()&&at.apply(pos.below()).isSolid();
            return at.apply(pos).isAir()&&at.apply(pos.below()).isSolid();
        }
    }

    /** The gate a dig can ask (MF-B7). Asked ONCE, before the first cut, with every cell of the burrow; on {@code true} the
     *  dig goes ahead, and {@link #cut} hears of each block removed (to book its revert). */
    public interface Site {
        boolean begin(ServerLevel level,List<BlockPos> cells);
        default void cut(ServerLevel level,BlockPos pos,BlockState was) {}
    }

    /** A block that falls when it loses its support (sand, red sand, gravel, concrete powder, suspicious sand, anvils): a roof
     *  of one would run into the burrow. */
    public static boolean falls(BlockState state) {
        return state.getBlock() instanceof Fallable||state.is(BlockTags.SAND)||state.is(org.realisticworldgen.fabric.RockContent.SANDS_TAG)
                ||state.is(org.realisticworldgen.fabric.RockContent.GRAVELS_TAG);
    }

    /** A place to dig: the mouth, the way in and the cells cut. */
    public record Plan(BlockPos mouth,Direction into,BlockPos chamber,List<BlockPos> cells) {}

    // Check the complete footprint before asking fits() for blocks beyond the mouth.
    private static boolean footprintReady(BiPredicate<Integer,Integer> ready,BlockPos mouth,Direction into,Shape shape) {
        int x=mouth.getX(),z=mouth.getZ(),dx=into.getStepX(),dz=into.getStepZ();
        if(!ready.test(x+dx,z+dz)||!ready.test(x+2*dx,z+2*dz))return false;
        if(shape!=Shape.AARDVARK)return true;
        for(int i=0;i<=2;i++,x+=dx,z+=dz)
            if(!ready.test(x+dz,z+dx)||!ready.test(x-dz,z-dx))return false;
        return ready.test(x,z); // far wall
    }

    /** Somewhere to dig, PURE over a block reader: a face of {@code diggable} earth within {@code range} of {@code from} (a cell
     *  up or down) with standing room in front of it and the shape's rules satisfied. Expanding shells, so the near answer is
     *  found first. {@code loaded} says whether a column may be read. Null when there is none. */
    public static Plan plan(Function<BlockPos,BlockState> at,BiPredicate<Integer,Integer> loaded,BlockPos from,
                            Shape shape,Predicate<BlockState> diggable,int range) {
        var cursor=new BlockPos.MutableBlockPos();
        for(int r=1;r<=range;r++) {
            for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
                if(Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
                if(!loaded.test(from.getX()+dx,from.getZ()+dz))continue;
                for(int dy=-1;dy<=1;dy++) {
                    cursor.set(from.getX()+dx,from.getY()+dy,from.getZ()+dz);
                    if(!diggable.test(at.apply(cursor))) continue;
                    for(var side:Direction.Plane.HORIZONTAL) {
                        // Standing room in front of the mouth, so the animal can reach it.
                        var front=cursor.relative(side.getOpposite());
                        if(!loaded.test(front.getX(),front.getZ())||!at.apply(front).isAir())continue;
                        if(!footprintReady(loaded,cursor,side,shape))continue;
                        var mouth=cursor.immutable();
                        if(!shape.fits(at,diggable,mouth,side)) continue;
                        return new Plan(mouth,side,mouth.relative(side,2),shape.cells(mouth,side));
                    }
                }
            }
        }
        return null;
    }

    @Override public boolean canUse() {
        if(LandStock.stocked(mob)) return false; // AB-2b: a stocked animal writes no block
        if(mob.level().isClientSide()) return false;
        if(--look>0) return false;
        look=LOOK_EVERY;
        if(!wanted.getAsBoolean()) return false;
        // An animal that already has one goes back to it. The search below is the expensive thing this animal does and
        // it should do it once in its life, not once a night.
        var held=keeps.kept();
        if(held!=null&&held.closerThan(mob.blockPosition(),KEEP_RANGE)
                &&(!ready((ServerLevel)mob.level(),held,0)||shape.open(mob.level()::getBlockState,held))) return false;
        return find();
    }
    @Override public boolean canContinueToUse() {return chamber!=null&&cut<=shape.count;}
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {timer=0;cut=0;walked=0;begun=false;busy.setDoing(MobBehaviour.Doing.DIG);}
    @Override public void stop() {
        mouth=null;chamber=null;into=null;cells=null;
        busy.setDoing(MobBehaviour.Doing.IDLE);busy.setDoingPhase(0);
        mob.getNavigation().stop();
    }

    // The site gate checks a cube about the tunnel. During cutting, the three cells and
    // their water neighbours fit within two blocks of that same centre.
    private static boolean ready(ServerLevel level,BlockPos at,int radius) {
        for(int x=(at.getX()-radius)>>4;x<=((at.getX()+radius)>>4);x++)
            for(int z=(at.getZ()-radius)>>4;z<=((at.getZ()+radius)>>4);z++)
                if(level.getChunkSource().getChunkNow(x,z)==null)return false;
        return true;
    }

    @Override public void tick() {
        if(chamber==null) return;
        var level=(ServerLevel)mob.level();
        if(!ready(level,cells.get(1),site!=null&&!begun?NaturalSite.RADIUS:2)) {chamber=null;return;}
        mob.getLookControl().setLookAt(mouth.getX()+.5,mouth.getY()+.5,mouth.getZ()+.5);
        if(!mob.blockPosition().closerThan(mouth,REACH)) {
            // A bank can look diggable across a ravine. Don't keep MOVE forever or repath every tick.
            if(++walked>UseBurrowGoal.GIVE_UP) {chamber=null;return;}
            if((walked-1)%MobBehaviour.SEARCH_EVERY==0&&mob.getNavigation().isDone())
                mob.getNavigation().moveTo(mouth.getX()+.5,mouth.getY(),mouth.getZ()+.5,speed);
            return;
        }
        mob.getNavigation().stop();
        // A cut takes 45 ticks. A sealed entrance must stop the aardvark before the
        // next cut or before it remembers an inaccessible chamber. All cells are in ready() above.
        if(shape==Shape.AARDVARK&&(timer==0||timer==DIG_TICKS-1)) {
            if(!level.getBlockState(mouth.relative(into.getOpposite())).isAir()) {chamber=null;return;}
            for(int i=0;i<cut;i++)if(!level.getBlockState(cells.get(i)).isAir()) {chamber=null;return;}
        }
        // MF-B7: the gate is asked once, with every cell, before the first block goes.
        if(site!=null&&!begun) {
            begun=true;
            if(!site.begin(level,cells)) {chamber=null;return;}
        }
        busy.setDoing(MobBehaviour.Doing.DIG);
        busy.setDoingPhase(timer/(float)DIG_TICKS);
        var next=step(cut);
        if(next==null) {finish(level);return;}
        if(timer%6==0) level.levelEvent(2001,next,Block.getId(level.getBlockState(next)));
        if(++timer<DIG_TICKS) return;
        timer=0;
        var was=level.getBlockState(next);
        // Dug only where nothing beside it or over it would run in (RunningWater): a burrow into a bank that holds a
        // stream back stops at the last block of earth, as an animal's does when it strikes wet ground.
        if(diggable.test(was)&&!org.realisticworldgen.fabric.RunningWater.releases(level,next)) {
            level.removeBlock(next,false);
            level.setBlock(next,Blocks.AIR.defaultBlockState(),3);
            level.playSound(null,next,shape.cutSound(),SoundSource.NEUTRAL,.8F,.7F);
            if(site!=null) site.cut(level,next,was);
        } else if(shape==Shape.AARDVARK) {chamber=null;return;}
        else if(diggable.test(was)) {finish(level);return;}
        if(++cut>shape.count) finish(level);
    }
    private void finish(ServerLevel level) {
        keeps.keep(chamber);
        cut=shape.count+1;
    }

    /** The blocks of the burrow, in the order they are cut ({@link Shape#cells}), or null past the last. */
    private BlockPos step(int index) {
        return index<shape.count?cells.get(index):null;
    }

    /** Somewhere to dig, found with {@link #plan} on this animal's level. */
    private boolean find() {
        var level=(ServerLevel)mob.level();
        var from=mob.blockPosition();
        // The aardvark's far wall is the outermost read, three beyond the mouth.
        int r=RANGE+3,x0=(from.getX()-r)>>4,z0=(from.getZ()-r)>>4;
        int width=((from.getX()+r)>>4)-x0+1,depth=((from.getZ()+r)>>4)-z0+1;
        var chunks=new net.minecraft.world.level.chunk.LevelChunk[width*depth];
        for(int x=0;x<width;x++)for(int z=0;z<depth;z++)
            chunks[x*depth+z]=level.getChunkSource().getChunkNow(x0+x,z0+z);
        var found=plan(p->chunks[((p.getX()>>4)-x0)*depth+((p.getZ()>>4)-z0)].getBlockState(p),
                (x,z)->chunks[((x>>4)-x0)*depth+((z>>4)-z0)]!=null,from,shape,diggable,RANGE);
        if(found==null) return false;
        mouth=found.mouth();into=found.into();chamber=found.chamber();cells=found.cells();
        return true;
    }
    /** Enough earth over the chamber that its roof holds and it is dark inside: what makes the hole a burrow and not
     *  a pit. */
    private static boolean roofed(Function<BlockPos,BlockState> at,BlockPos room) {
        for(int up=2;up<=ROOF+1;up++) if(!at.apply(room.above(up)).isSolid()) return false;
        return true;
    }
    /** The earth a burrowing animal will cut: soil, sand and gravel, and never rock, a player's block or a mound. */
    public static boolean earth(BlockState state) {
        return state.is(BlockTags.DIRT)||state.is(Blocks.GRASS_BLOCK)||state.is(Blocks.COARSE_DIRT)
                ||state.is(Blocks.ROOTED_DIRT)||state.is(Blocks.PODZOL)||state.is(BlockTags.SAND)
                ||state.is(Blocks.GRAVEL)||state.is(Blocks.CLAY);
    }
    /** Where the animal's burrow is, for a renderer and for a spawn rule. */
    public BlockPos chamber() {return chamber;}
    /** The shape this goal digs ({@link Shape#PANGOLIN} unless built with another). */
    public Shape shape() {return shape;}
}
