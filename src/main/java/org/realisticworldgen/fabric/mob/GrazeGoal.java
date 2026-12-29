package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.fabric.FynbosContent;
import org.realisticworldgen.fabric.fauna.DesertTortoise;
import org.realisticworldgen.fabric.fauna.RockHyrax;
import org.realisticworldgen.fabric.fauna.SnowshoeHare;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;
import java.util.function.ToIntBiFunction;
import java.util.function.ToIntFunction;

public final class GrazeGoal extends Goal {
    public static final int LOOK_EVERY=50,RANGE=6,BITE_TICKS=60,MOST=5;

    private final PathfinderMob mob;
    private final MobBehaviour.Busy busy;
    private final double speed;
    private final BooleanSupplier hungry;
    private BooleanSupplier mayStart=()->true;
    /** What a patch is worth, 0 for nothing to eat: the plant or ground at the position, and the block under it. */
    private final ToIntFunction<BlockState> worth;
    /** Told at each finished bite, with what the patch was worth. */
    private final java.util.function.IntConsumer ate;
    private BlockPos at;
    private Block hyraxBite;
    private int look,timer,made,walked;
    /** Whether it has had its first bite: after that it drifts from patch to patch with its head still down. */
    private boolean grazing;
    /** MF-G0k: the optional claim on the patch being cropped. Off (kind 0) unless {@link #claim} is called, so the bear's
     *  goal is exactly what it was. With it, two animals never crop one patch: a held patch is not chosen. */
    private byte claimKind;
    private int claimCapacity;
    private BlockPos held;

    public GrazeGoal(PathfinderMob mob,MobBehaviour.Busy busy,double speed,BooleanSupplier hungry,
                     ToIntFunction<BlockState> worth,java.util.function.IntConsumer ate) {
        this.mob=mob;this.busy=busy;this.speed=speed;this.hungry=hungry;this.worth=worth;this.ate=ate;
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.LOOK));
    }

    /** MF-G0k. Turns the claim on: the patch this animal crops is held under {@code kind} (the caller's, never a constant of
     *  this class) with {@code capacity} animals at most, refreshed while it grazes and released when it stops. Returns the
     *  goal so a registration line can chain it. Default off. */
    public GrazeGoal claim(byte kind,int capacity) {
        this.claimKind=kind;this.claimCapacity=Math.max(1,capacity);
        return this;
    }

    /** Evaluate occasional starts only when looking for a patch, never while chewing. */
    public GrazeGoal startWhen(BooleanSupplier condition) {
        mayStart=condition;
        return this;
    }

    /** What a bear, a boar or a deer would crop: the grasses and ferns, flowers, and the turf itself. Worth more for the
     *  lush plants, most for rooted dirt (roots) and moss and podzol (bulbs, fungi, the forest floor's roots). */
    public static int forage(BlockState state) {
        if(state.is(Blocks.ROOTED_DIRT)||state.is(Blocks.HANGING_ROOTS)||state.is(org.realisticworldgen.fabric.SpeleoContent.HANGING_ROOT)) return 4;
        if(state.is(Blocks.FERN)||state.is(Blocks.LARGE_FERN)||state.is(Blocks.TALL_GRASS)) return 3;
        if(state.is(BlockTags.FLOWERS)||state.is(Blocks.SHORT_GRASS)||state.is(Blocks.BUSH)) return 2;
        if(state.is(Blocks.PODZOL)||state.is(Blocks.MOSS_BLOCK)||state.is(Blocks.GRASS_BLOCK)) return 1;
        return 0;
    }

    @Override public boolean canUse() {
        if(mob.level().isClientSide()||!mob.isAlive()||mob.isPassenger()) return false;
        if(--look>0) return false;
        look=LOOK_EVERY+mob.getRandom().nextInt(20);
        if(!hungry.getAsBoolean()||!mayStart.getAsBoolean()) return false;
        at=find(null);
        return at!=null;
    }
    @Override public boolean canContinueToUse() {
        return at!=null&&mob.isAlive()&&!mob.isPassenger()&&made<MOST&&walked<120&&hungry.getAsBoolean();
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {timer=0;made=0;walked=0;grazing=false;busy.setDoing(MobBehaviour.Doing.IDLE);}
    @Override public void stop() {
        at=null;drop();
        busy.setDoing(MobBehaviour.Doing.IDLE);
        busy.setDoingPhase(0);
        if(!mob.isPassenger())mob.getNavigation().stop();
    }

    @Override public void tick() {
        if(at==null) return;
        if(!(mob.level() instanceof ServerLevel level)||!mob.isAlive()||mob.isPassenger()||!level.hasChunkAt(at)) {
            at=null;drop();return;
        }
        var blocks=level.getChunkSource().getChunkNow(at.getX()>>4,at.getZ()>>4);
        if(blocks==null) {at=null;drop();return;}
        if(held!=null&&(mob.tickCount%20==0||timer==BITE_TICKS-1)
                &&!Spots.Claims.of(level).refresh(held,claimKind,mob.getUUID(),level.getGameTime())) {
            at=null;drop();return;
        }
        mob.getLookControl().setLookAt(at.getX()+.5,at.getY()+.2,at.getZ()+.5,10,40);
        double dx=at.getX()+.5-mob.getX(),dz=at.getZ()+.5-mob.getZ();
        // The mouth is out in front of the animal: it is close enough when the patch is under its head, not its feet.
        double reach=mob.getBbWidth()*.5+1.2;
        if(dx*dx+dz*dz>reach*reach||Math.abs(mob.getBlockY()-at.getY())>2) {
            timer=0;
            walked++;
            // Between patches the head stays down and the pace is a drift: that is grazing, not walking somewhere.
            if(mob.getNavigation().isDone()) Spots.Mover.of(mob).pathTo(at,grazing?speed*.6:speed);
            busy.setDoing(grazing?MobBehaviour.Doing.GRAZE:MobBehaviour.Doing.IDLE);
            return;
        }
        var state=blocks.getBlockState(at);
        if(mob instanceof RockHyrax) {
            // Follow this plant through a bite. A broken heath must not turn into a meal of podzol.
            if(timer==0) hyraxBite=fynbos(state)?state.getBlock():null;
            if(hyraxBite!=null&&(!state.is(hyraxBite)||mob.getBlockY()!=at.getY())) {
                stop();
                return;
            }
        }
        // A bush can disappear between selection and the next visible nibble.
        if((mob instanceof SnowshoeHare||hyraxBite!=null)&&timer%15==7
                &&(!hungry.getAsBoolean()||worthAt(blocks,at,new BlockPos.MutableBlockPos())<=0)) {
            stop();
            return;
        }
        grazing=true;
        mob.getNavigation().stop();
        busy.setDoing(MobBehaviour.Doing.GRAZE);
        busy.setDoingPhase(timer/(float)BITE_TICKS);
        boolean upright=mob instanceof SnowshoeHare hare&&hare.grazePlant(state);
        // A bite: the tear and the bits of the plant coming off it, which is all that happens to the plant.
        if(timer%15==7) {
            var hit=state.isAir()?SoundEvents.GRASS.hitSound():state.getSounds(level).hitSound();
            hit.ifPresent(sound->level.playSound(null,at,sound.value(),SoundSource.NEUTRAL,.5F,.7F+mob.getRandom().nextFloat()*.2F));
            var shown=state.isAir()?blocks.getBlockState(at.below()):state;
            double biteHeight=upright?(mob.isBaby()?.25:.34):.15;
            if(!shown.isAir()) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,shown),
                    at.getX()+.5,at.getY()+biteHeight,at.getZ()+.5,3,.2,.05,.2,.01);
        }
        if(++timer<BITE_TICKS) return;
        // This tick can fall between selector checks. The animal or the patch may have changed.
        int value=worthAt(blocks,at,new BlockPos.MutableBlockPos());
        if(value<=0||!hungry.getAsBoolean()) {at=null;drop();return;}
        timer=0;made++;
        ate.accept(value);
        // On to the next patch, a step or two away: a grazing animal drifts.
        var next=find(at);
        at=next;
    }

    private static boolean fynbos(BlockState state) {
        return state.is(FynbosContent.RESTIO)||state.is(FynbosContent.ERICA);
    }

    private int worthAt(BlockGetter blocks,BlockPos pos,BlockPos.MutableBlockPos below) {
        var level=mob.level();
        boolean hare=mob instanceof SnowshoeHare;
        var state=blocks.getBlockState(pos);
        boolean browse=mob instanceof RockHyrax&&fynbos(state);
        boolean standing=browse||hare&&!state.isAir()&&SnowshoeHare.standingFood(state);
        if(standing||!state.isAir()&&!state.canBeReplaced()) {
            // Only count a safe plant at mouth height, never the block underneath it.
            if(!(mob instanceof DesertTortoise||standing)||pos.getY()!=mob.getBlockY()||state.isSolid()
                    ||state.is(Blocks.WITHER_ROSE)||!state.getFluidState().isEmpty()) return 0;
            // MF-B9: give restio and erica the same worth as short grass and flowers.
            int bite=browse?2:worth.applyAsInt(state);
            if(bite<=0||!state.getCollisionShape(level,pos).isEmpty()) return 0;
            var support=blocks.getBlockState(below.set(pos).move(0,-1,0));
            return support.getFluidState().isEmpty()&&!support.is(Blocks.MAGMA_BLOCK)
                    &&support.isFaceSturdy(level,below,Direction.UP)?bite:0;
        }
        if(!state.getFluidState().isEmpty())return 0;
        var ground=blocks.getBlockState(below.set(pos).move(0,-1,0));
        if(!ground.isSolid())return 0;
        return Math.max(worth.applyAsInt(state),worth.applyAsInt(ground));
    }

    /** Whether the claim is on (default no). */
    boolean claiming() {return claimKind!=0;}

    /** Gives the held patch back (the claim, when it is on). */
    private void drop() {
        if(held==null) return;
        Spots.Claims.of(mob.level()).release(held,claimKind,mob.getUUID());
        held=null;
    }

    /** The best patch near the animal -- or, after a bite, near the last one but not ON it -- with a little chance in
     *  the choice so a grazing animal does not walk a raster. With the claim on, the chosen patch is held and the one
     *  held before is let go. */
    private BlockPos find(BlockPos after) {
        var level=mob.level();
        var from=after!=null?after:mob.blockPosition();
        var cursor=new BlockPos.MutableBlockPos();
        var patch=loadedPatches(from,after!=null,level.getChunkSource()::getChunkNow,
                (blocks,c)->worthAt(blocks,c,cursor));
        var claims=claimKind!=0?Spots.Claims.of(level):null;
        var best=choose(from,after!=null,mob.getRandom(),patch,claims,claimKind,claimCapacity,mob.getUUID(),level.getGameTime());
        if(claims!=null) {
            if(held!=null&&!held.equals(best)) drop();
            if(best!=null) {
                if(claims.claim(best,claimKind,mob.getUUID(),claimCapacity,level.getGameTime())) held=best;
                else best=null;
            }
        }
        return best;
    }

    private static int range(boolean drifting) {return drifting?3:RANGE;}

    @FunctionalInterface interface ChunkLookup {BlockGetter ready(int x,int z);}

    /** One nonblocking lookup per intersecting chunk (at most four). Never retain a miss past this search. */
    static ToIntFunction<BlockPos> loadedPatches(BlockPos from,boolean drifting,ChunkLookup lookup,
                                                 ToIntBiFunction<BlockGetter,BlockPos> worth) {
        int r=range(drifting);
        int x0=(from.getX()-r)>>4,z0=(from.getZ()-r)>>4;
        int width=((from.getX()+r)>>4)-x0+1,depth=((from.getZ()+r)>>4)-z0+1;
        var chunks=new BlockGetter[width*depth];
        for(int x=0;x<width;x++)for(int z=0;z<depth;z++)
            chunks[x*depth+z]=lookup.ready(x0+x,z0+z);
        return pos->{
            var blocks=chunks[((pos.getX()>>4)-x0)*depth+((pos.getZ()>>4)-z0)];
            return blocks==null?0:worth.applyAsInt(blocks,pos);
        };
    }

    /** The choice, pure over a patch-worth function ({@code patchWorth} gives 0 for a cell that is not a reachable patch)
     *  so {@code GrazeClaimTests} runs it on a fake meadow beside a copy of what it replaced. {@code claims} null is the
     *  unclaimed choice, identical to the old one draw for draw; with claims, a patch that {@code capacity} others hold is
     *  passed over (its draw is not taken). {@code drifting} is the pick after a bite: near the last patch, not on it. */
    static BlockPos choose(BlockPos from,boolean drifting,net.minecraft.util.RandomSource random,ToIntFunction<BlockPos> patchWorth,
                           Spots.Claims claims,byte kind,int capacity,java.util.UUID who,long now) {
        var cursor=new BlockPos.MutableBlockPos();
        BlockPos best=null;float bestScore=0;
        int range=range(drifting);
        for(int dx=-range;dx<=range;dx++) for(int dz=-range;dz<=range;dz++) {
            if(drifting&&Math.abs(dx)+Math.abs(dz)<1) continue;
            for(int dy=-2;dy<=2;dy++) {
                cursor.set(from.getX()+dx,from.getY()+dy,from.getZ()+dz);
                int w=patchWorth.applyAsInt(cursor);
                if(w<=0) continue;
                if(claims!=null&&!claims.free(cursor,kind,who,capacity,now)) continue;
                float score=w+random.nextFloat()*1.5F-(float)Math.sqrt(dx*dx+dz*dz)*(drifting?.7F:.15F);
                if(score>bestScore) {bestScore=score;best=cursor.immutable();}
                break;
            }
        }
        return best;
    }
}
