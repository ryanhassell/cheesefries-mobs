package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.fabric.GreyMudBlock;
import org.realisticworldgen.fabric.WorldgenContent;

import java.util.EnumSet;

/** R365, R302. An otter remembers a bank and slides down it repeatedly for play.
 *  When terrain changes are allowed the trail remains as vanilla mud. */
public final class SlideGoal extends Goal {
    /** How far it will look for a bank worth sliding down, and how often it thinks about it. */
    public static final int RANGE=14,THINK_EVERY=140;
    /** How often it feels like a slide, in ticks: often, because R365 says again and again, and an otter that slid
     *  once an hour would not read as an animal that does this for fun. */
    public static final int WANT_EVERY=420;
    /** The bank: how far it drops and how far that drop is spread over. Steeper than this and an otter falls; shallower
     *  and it is a beach. */
    public static final int DROP_LEAST=2,DROP_MOST=5,RUN_MOST=5;
    /** How many times it goes down in one session, and how long one run down takes. */
    public static final int RUNS=3,RUN_TICKS=26;
    /** The push down the chute, in blocks a tick. */
    public static final double SHOVE=.30;

    private final PathfinderMob mob;
    private final MobBehaviour.Busy busy;
    private final MobBehaviour.Keeps keeps;
    private final double speed;
    private Direction downhill;
    private int think,since,run,timer;
    private final OtterBank.Approach walk=new OtterBank.Approach();
    /** OTTER-SWIM 2.3. An animal's own say on whether it feels like a slide now, and the least gap between two sessions in
     *  ticks. Both off by default (every other user of this goal is unchanged). */
    private java.util.function.BooleanSupplier gate;
    private int gap;
    private long lastEnd=Long.MIN_VALUE/2;
    public SlideGoal gated(java.util.function.BooleanSupplier gate,int gapTicks) {this.gate=gate;this.gap=gapTicks;return this;}
    /** Pure: whether the least gap since the last session has passed. */
    public static boolean gapPassed(long now,long lastEnd,int gap) {return now-lastEnd>=gap;}

    public SlideGoal(PathfinderMob mob,MobBehaviour.Busy busy,MobBehaviour.Keeps keeps,double speed) {
        this.mob=mob;this.busy=busy;this.keeps=keeps;this.speed=speed;
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.LOOK,Goal.Flag.JUMP));
    }

    @Override public boolean canUse() {
        if(LandStock.stocked(mob)) return false; // AB-2b: a stocked animal writes no block
        if(mob.level().isClientSide()||!OtterBank.free(mob)) return false;
        if(gate!=null&&(!gate.getAsBoolean()||!gapPassed(mob.tickCount,lastEnd,gap))) return false;
        since++;
        if(--think>0) return false;
        think=THINK_EVERY;
        if(since<WANT_EVERY) return false;
        var top=keeps.kept();
        if(top!=null&&!mob.level().isLoaded(top)) return false;
        if(top==null||(downhill=wayDown(mob.level(),top))==null) {
            var found=find();
            if(found==null) return false;
            keeps.keep(found);
            downhill=wayDown(mob.level(),found);
            if(downhill==null) {keeps.keep(null);return false;}
        }
        return keeps.kept().closerThan(mob.blockPosition(),RANGE+6);
    }
    @Override public boolean canContinueToUse() {return OtterBank.free(mob)&&keeps.kept()!=null&&run<RUNS;}
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {run=0;timer=0;walk.begin(mob.tickCount);busy.setDoing(MobBehaviour.Doing.IDLE);}
    @Override public void stop() {
        lastEnd=mob.tickCount;
        since=0;run=0;timer=0;busy.setDoing(MobBehaviour.Doing.IDLE);busy.setDoingPhase(0);mob.getNavigation().stop();
    }

    @Override public void tick() {
        var top=keeps.kept();
        if(top==null||downhill==null||!canContinueToUse()) return;
        var level=(ServerLevel)mob.level();
        if(!level.isLoaded(top)||gate!=null&&!gate.getAsBoolean()) {run=RUNS;return;}
        // Up the bank to the top of the chute, every time: an otter walks back up to slide down again, which is the
        // half of the behaviour that makes it read as play rather than as travel.
        if(timer==0&&!mob.blockPosition().closerThan(top.above(),2)) {
            busy.setDoing(MobBehaviour.Doing.IDLE);
            if(walk.expired(mob.tickCount)) {run=RUNS;return;}
            if(mob.getNavigation().isDone()&&walk.tryPath(mob.tickCount))
                mob.getNavigation().moveTo(top.getX()+.5,top.getY()+1,top.getZ()+.5,speed);
            return;
        }
        mob.getNavigation().stop();
        busy.setDoing(MobBehaviour.Doing.SLIDE);
        busy.setDoingPhase(timer/(float)RUN_TICKS);
        if(timer==0) {
            if(wayDown(level,top)!=downhill) {run=RUNS;return;}
            MobBehaviour.faceAway(mob,mob);
            float yaw=downhill.toYRot();
            mob.setYRot(yaw);mob.yBodyRot=yaw;mob.yHeadRot=yaw;
            level.playSound(null,top,org.realisticworldgen.fabric.AtmosphereContent.voice("river_otter","slide"),
                    SoundSource.NEUTRAL,.9F,.95F+mob.getRandom().nextFloat()*.1F);
            if(OtterBank.mayAlter(LandStock.stocked(mob),NaturalSite.griefing(level))) wear(level,top);
        }
        // The otter propels itself, even when the bank cannot be altered.
        mob.setDeltaMovement(mob.getDeltaMovement().add(downhill.getStepX()*SHOVE,-.03,downhill.getStepZ()*SHOVE));
        if(++timer<RUN_TICKS&&!mob.isInWater()) return;
        timer=0;
        run++;
        walk.begin(mob.tickCount);
    }

    public static boolean wearable(BlockState state) {
        // #substrate_overworld and not #dirt: on 26.3 a grass bank is not dirt, and a grass bank is where an otter slides.
        return state.is(net.minecraft.tags.BlockTags.SUBSTRATE_OVERWORLD)||state.is(Blocks.MUD)
                ||state.is(Blocks.CLAY)||state.is(net.minecraft.tags.BlockTags.SAND)
                ||state.is(WorldgenContent.CHURNED_EARTH)||state.getBlock() instanceof GreyMudBlock;
    }

    /** Follow the bank down to the water, leaving mud on suitable ground. */
    private void wear(ServerLevel level,BlockPos top) {
        var at=top;
        for(int step=0;step<=RUN_MOST+DROP_MOST;step++) {
            var state=level.getBlockState(at);
            if(level.getFluidState(at).is(FluidTags.WATER)) break;
            if(wearable(state)) {
                var worn=Blocks.MUD.defaultBlockState();
                if(worn!=state&&!level.setBlock(at,worn,Block.UPDATE_ALL)) break;
                if(level.getBlockState(at)!=worn) break;
                // The turf over a chute goes: that is what worn means.
                // The turf and the plants on it -- never water, which is replaceable too, and never a plant a pond's
                // edge stands against (RunningWater).
                var over=level.getBlockState(at.above());
                if(OtterBank.turf(over)&&over.canBeReplaced()&&over.getFluidState().isEmpty()
                        &&!org.realisticworldgen.fabric.RunningWater.releases(level,at.above()))
                    level.setBlock(at.above(),net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
            }
            var next=at.relative(downhill);
            if(!level.isLoaded(next)) break;
            // Follow the ground down, at most a block a step.
            if(level.getBlockState(next).isSolid()) next=next.above();
            else if(!level.getBlockState(next.below()).isSolid()&&!level.getFluidState(next.below()).is(FluidTags.WATER))
                next=next.below();
            at=next;
        }
    }

    /** Which way the bank falls away from this block, or null if it does not fall far enough or does not end in water.
     *  This is the whole test for "a muddy bank into the water" and it is asked of the four ways off the block. */
    private static Direction wayDown(LevelReader level,BlockPos top) {
        if(!wearable(level.getBlockState(top))) return null;
        for(var way:Direction.Plane.HORIZONTAL) {
            int y=top.getY();
            boolean water=false;
            var at=top;
            for(int step=1;step<=RUN_MOST+DROP_MOST;step++) {
                at=at.relative(way);
                if(!level.hasChunkAt(at)) break;
                // Down at most a block a step, and never up: a chute goes one way.
                int fell=0;
                while(fell<2&&!level.getBlockState(at.below()).isSolid()
                        &&!level.getFluidState(at.below()).is(FluidTags.WATER)) {at=at.below();fell++;}
                if(level.getFluidState(at).is(FluidTags.WATER)) {water=true;break;}
                if(level.getBlockState(at).isSolid()) break;   // a wall: not a bank
            }
            int drop=y-at.getY();
            if(water&&drop>=DROP_LEAST&&drop<=DROP_MOST) return way;
        }
        return null;
    }

    /** A bank worth sliding down: expanding shells, once, and then remembered for the animal's life. */
    private BlockPos find() {
        var level=mob.level();
        var from=mob.blockPosition();
        var cursor=new BlockPos.MutableBlockPos();
        for(int r=1;r<=RANGE;r++) {
            for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
                if(Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
                if(!level.isLoaded(cursor.set(from.getX()+dx,from.getY(),from.getZ()+dz))) continue;
                for(int dy=DROP_MOST;dy>=0;dy--) {
                    cursor.set(from.getX()+dx,from.getY()+dy,from.getZ()+dz);
                    if(!level.getBlockState(cursor.above()).isAir()) continue;
                    var here=cursor.immutable();
                    if(wayDown(level,here)==null) continue;
                    return here;
                }
            }
        }
        return null;
    }
}
