package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import org.realisticworldgen.fabric.RunningWater;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;

import java.util.EnumSet;

/** R364, R366. KEEPING A HOLE IN THE ICE OPEN, AND GOING BACK TO IT.
 *
 *  R364: "A pod keeps its breathing holes open in the ice and returns to them, SO A HOLE IN AN ICE SHEET MEANS
 *  NARWHALS ARE WORKING BENEATH IT and a player standing on the ice will see them come up." That sentence is an
 *  instruction about what a player finds, not about what the animal feels, and it is what this goal is built
 *  backwards from: the hole is the artefact, it persists in the world, it is visible from above without the animal
 *  being visible at all, and it is maintained -- because a hole that froze over and was never reopened would be a
 *  puddle a player walked past.
 *
 *  <h2>Look for a hole before making one</h2>
 *  That single ordering is the whole of "a POD keeps its holes". An animal that made its own hole whenever it wanted
 *  air would pepper an ice sheet with one-use holes and there would be no such thing as a pod's hole; an animal that
 *  looks for an open one first, and only cuts a new one when there is none within reach, concentrates a pod onto a
 *  few holes without any animal ever being told about a pod. It is the same rule that makes a heronry a heronry --
 *  look for one of your own kind first -- applied to a place instead of to a nest.
 *
 *  <h2>Cutting and keeping</h2>
 *  The lid is found by looking UP from the animal for the first thing that is not water, which is a handful of block
 *  reads and needs no heightmap. Ice over it becomes water; the hole is then a column of water with ice all round it,
 *  which is exactly what a hole in a sheet looks like from above, and vanilla's own freezing will try to close it
 *  again in cold biomes -- so returning to it is not decoration, it is maintenance. Kept through
 *  {@link MobBehaviour.Keeps}, so the animal goes back to the SAME one.
 *
 *  <h2>A hole never spills</h2>
 *  Opening a hole turns a block of ice into a block of water, and the game runs water that stands beside air or over
 *  it. A lid in a sheet on the sea is level with the sea -- ice all round it, the sea under it -- and opens safely;
 *  but ice can stand a block over the water at a floe's edge or a lake's shore, and a hole cut there is a source beside
 *  air. So a lid is only ever opened where the water it becomes would not run
 *  ({@link org.realisticworldgen.fabric.RunningWater}): standing water under it, loaded ground round it, and nothing
 *  beside or under it the fluid engine would move into. {@link #choose} only picks a lid that passes, so the animal
 *  swims to one it can open. Closing needs nothing: vanilla's freezing turns the water back to ice, and ice runs
 *  nowhere.
 *
 *  <h2>Cheap</h2>
 *  Nothing happens at all until the animal actually needs air, which is a counter. The search for an existing hole
 *  runs at most once every {@link MobBehaviour#SEARCH_EVERY} ticks and looks at a ring of columns rather than a
 *  volume. Cutting is a handful of block writes, once. */
public class BreathingHoleGoal extends Goal {
    private final Mob mob;
    private final double speed;
    private final int reach,wantAir,stay;
    private final java.util.function.Consumer<Boolean> surfacing;
    private final SoundEvent blow;

    /** How far up the goal will look for the lid before deciding there is nothing over this water, and how wide a
     *  hole is cut. ONE BLOCK: R364's animal is not an icebreaker, and a hole a player can fall through is the point
     *  of the thing being findable. */
    public static final int CEILING=24,WIDE=0;
    /** How close the animal has to be under the hole to breathe through it. */
    public static final double UNDER=2.4;

    private BlockPos hole;
    private int staying,search,air;

    /** @param wantAir   ticks between one breath and the next: a whale's own clock, not vanilla's air supply.
     *  @param surfacing told when the animal is actually up in the hole with its head out, which is the one moment
     *                   R364 promises a player on the ice. */
    public BreathingHoleGoal(Mob mob,double speed,int reach,int wantAir,int stay,
            java.util.function.Consumer<Boolean> surfacing,SoundEvent blow) {
        this.mob=mob;this.speed=speed;this.reach=reach;this.wantAir=wantAir;this.stay=stay;
        this.surfacing=surfacing;this.blow=blow;
        this.air=mob.getRandom().nextInt(Math.max(1,wantAir));
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    /** The first block that is not water above a position, or null if the water runs to {@link #CEILING} without a
     *  lid on it. Written here rather than read off a heightmap because a heightmap answers for the whole column and
     *  this question is about the water the animal is actually in. */
    public static BlockPos lid(LevelReader level,BlockPos from) {
        if(!level.hasChunkAt(from.getX(),from.getZ())) return null;
        var cursor=new BlockPos.MutableBlockPos().set(from);
        for(int i=0;i<CEILING;i++) {
            cursor.move(0,1,0);
            if(!level.getFluidState(cursor).is(FluidTags.WATER)) return cursor.immutable();
        }
        return null;
    }
    /** Whether a column is an open hole: water at the surface with ice round it. This is the thing a player sees
     *  from the ice and the thing another animal of the pod looks for. */
    public static boolean open(LevelReader level,BlockPos at) {
        if(!RunningWater.loaded(level,at)||!level.getFluidState(at).is(FluidTags.WATER)) return false;
        if(!level.getBlockState(at.above()).isAir()) return false;
        for(var side:net.minecraft.core.Direction.Plane.HORIZONTAL)
            if(level.getBlockState(at.relative(side)).is(BlockTags.ICE)) return true;
        return false;
    }

    @Override public boolean canUse() {
        if(mob.level().isClientSide()||!mob.isInWater()) return false;
        if(--air>0) return false;
        if(--search>0) return false;
        search=MobBehaviour.SEARCH_EVERY;
        // The pod's own hole first, then any open hole within reach, and only then a new one.
        if(mob instanceof MobBehaviour.Keeps keeps&&keeps.kept()!=null) {
            var saved=keeps.kept();
            if(saved.closerThan(mob.blockPosition(),reach*2)&&(open(mob.level(),saved)||mayCut(saved))) {
                hole=saved;
                return true;
            }
            keeps.keep(null);
        }
        hole=found(mob.level(),mob.blockPosition(),reach);
        if(hole==null&&mob.level() instanceof ServerLevel level&&NaturalSite.griefing(level))
            hole=choose(level,mob.blockPosition(),reach);
        if(hole==null) return false;
        if(mob instanceof MobBehaviour.Keeps keeps) keeps.keep(hole);
        return true;
    }
    /** An open hole within reach, nearest first. Columns on expanding rings, and only the water level of each, so
     *  this is a ring walk and not a volume scan. */
    private static BlockPos found(Level level,BlockPos from,int reach) {
        var cursor=new BlockPos.MutableBlockPos();
        var above=lid(level,from);
        if(above!=null&&open(level,above.below())) return above.below();
        for(int r=2;r<=reach;r+=2) {
            for(int k=0;k<12;k++) {
                double angle=k*Math.PI/6;
                cursor.set(from.getX()+(int)Math.round(Math.cos(angle)*r),from.getY(),from.getZ()+(int)Math.round(Math.sin(angle)*r));
                var top=lid(level,cursor);
                if(top==null) continue;
                if(open(level,top.below())) return top.below();
            }
        }
        return null;
    }
    /** Somewhere to cut a new one: a lid of ICE over water deep enough to be worth surfacing in. Anything that is
     *  not ice -- a floe of packed ice, a boat, the underside of a cliff -- is left alone, because R364's animal
     *  breaks a skin of ice and is not a tunnelling machine. */
    private boolean mayCut(BlockPos at) {
        return mob.level() instanceof ServerLevel level&&NaturalSite.griefing(level)
                &&canOpen(level,at)&&level.getWorldBorder().isWithinBounds(at)
                &&mob.mayInteract(level,at)&&level.mayInteract(mob,at);
    }
    private BlockPos choose(Level level,BlockPos from,int reach) {
        var cursor=new BlockPos.MutableBlockPos();
        for(int r=1;r<=reach;r+=2) for(int k=0;k<8;k++) {
            double angle=k*Math.PI/4+r;
            cursor.set(from.getX()+(int)Math.round(Math.cos(angle)*r),from.getY(),from.getZ()+(int)Math.round(Math.sin(angle)*r));
            var top=lid(level,cursor);
            if(top==null) continue;
            if(mayCut(top)) return top;
        }
        return null;
    }
    /** Whether a lid may be opened: ice, with standing water under it, in loaded ground, and turned to water it would
     *  stand -- nothing beside or under it the game would run it into. */
    public static boolean canOpen(LevelReader level,BlockPos lid) {
        if(!RunningWater.loaded(level,lid)||!level.getBlockState(lid).is(Blocks.ICE)) return false;
        var above=level.getBlockState(lid.above());
        if(!above.isAir()&&!(above.is(Blocks.SNOW)&&level.getBlockState(lid.above(2)).isAir())) return false;
        if(!level.getFluidState(lid.below()).isSourceOfType(net.minecraft.world.level.material.Fluids.WATER)) return false;
        return !RunningWater.wouldRun(level,lid);
    }
    /** Opens a lid if it may be opened ({@link #canOpen}), and says whether it did: the ice becomes water, level with
     *  the water under it, and a skin of snow over it goes so the hole reads as a hole from on top of the ice. */
    public static boolean open(ServerLevel level,BlockPos lid) {
        if(!NaturalSite.griefing(level)||!canOpen(level,lid)) return false;
        // Water, not air: the hole is a hole in the sheet and the sea is still under it.
        if(!level.setBlock(lid,Blocks.WATER.defaultBlockState(),3)) return false;
        var over=lid.above();
        if(level.getBlockState(over).is(Blocks.SNOW)) level.setBlock(over,Blocks.AIR.defaultBlockState(),3);
        return true;
    }

    @Override public boolean canContinueToUse() {
        return hole!=null&&mob.isInWater()&&(staying>0||!mob.getNavigation().isDone());
    }
    @Override public void start() {
        staying=0;
        mob.getNavigation().moveTo(hole.getX()+.5,hole.getY(),hole.getZ()+.5,speed);
    }
    @Override public void stop() {
        hole=null;staying=0;air=wantAir/2+mob.getRandom().nextInt(Math.max(1,wantAir));
        surfacing.accept(false);
        mob.getNavigation().stop();
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public void tick() {
        if(hole==null) return;
        if(mob.position().distanceToSqr(hole.getX()+.5,hole.getY(),hole.getZ()+.5)>UNDER*UNDER) {
            if(mob.getNavigation().isDone()) mob.getNavigation().moveTo(hole.getX()+.5,hole.getY(),hole.getZ()+.5,speed);
            return;
        }
        mob.getNavigation().stop();
        // Another animal may have opened the hole first, or a player may
        // have capped it. Only give air while a real opening is overhead.
        if(!open(mob.level(),hole)) {
            if(staying==0&&mayCut(hole)) cut();
            if(!open(mob.level(),hole)) {
                if(mob instanceof MobBehaviour.Keeps keeps) keeps.keep(null);
                hole=null;
                staying=0;
                surfacing.accept(false);
                return;
            }
        }
        if(staying==0) {
            staying=stay;
            surfacing.accept(true);
            if(blow!=null) mob.level().playSound(null,hole.getX()+.5,hole.getY()+.5,hole.getZ()+.5,blow,
                    SoundSource.NEUTRAL,1.1F,.9F+mob.getRandom().nextFloat()*.2F);
        }
        // Up in the hole with the head out. Driven as velocity rather than as a path because a swimming navigation
        // will not take an animal into a one-block column and hold it there.
        mob.setDeltaMovement(mob.getDeltaMovement().add(0,.035,0).scale(.86));
        mob.setAirSupply(mob.getMaxAirSupply());
        if(--staying<=0) {
            hole=null;
            surfacing.accept(false);
        }
    }

    /** Opens the lid, and keeps it open on every return. Only ICE is taken, and only where the water it becomes would
     *  stand ({@link #open}): a skin of ice is what a whale's back breaks, and everything else stays exactly where it
     *  was. */
    private void cut() {
        if(!(mob.level() instanceof ServerLevel server)) return;
        for(int dx=-WIDE;dx<=WIDE;dx++) for(int dz=-WIDE;dz<=WIDE;dz++) {
            var at=hole.offset(dx,0,dz);
            if(open(server,at))
                server.sendParticles(ParticleTypes.SPLASH,at.getX()+.5,at.getY()+1,at.getZ()+.5,10,.3,.1,.3,.02);
        }
    }

    /** Whether the animal is up in the hole breathing, which the model draws as the head out and the blow going. */
    public boolean surfacing() {return hole!=null&&staying>0;}
    /** The hole this animal is working, for anything that wants to draw or count them. */
    public BlockPos hole() {return hole;}
}
