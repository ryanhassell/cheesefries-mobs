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
import org.realisticworldgen.fabric.MudChuteBlock;

import java.util.EnumSet;

/** R365, R302. THE SLIDE, AND THE CHUTE IT WEARS.
 *
 *  R365's central clause, and the reason this animal is in the mod at all: it "slides -- again and again, on its
 *  belly, down the same muddy bank into the water, FOR NO REASON BUT THAT IT WANTS TO. The slide is real: a worn chute
 *  in the bank that stays there, WHICH A PLAYER FINDS AND CAN USE THEMSELVES."
 *
 *  Three things in that sentence are requirements and all three are here:
 *  <ul>
 *  <li><b>Again and again, down the SAME bank.</b> The chute is the animal's kept place ({@link MobBehaviour.Keeps}):
 *      found once, remembered, and gone back to. An otter that slid down a different bank each time would leave
 *      scuffs; one that keeps a chute leaves a landmark, which is the same argument {@link MarkTreeGoal} makes for a
 *      bear's tree and is why both animals remember one place rather than a kind of place.</li>
 *  <li><b>For no reason but that it wants to.</b> There is NO hunger gate, no season gate and no threat gate on this
 *      goal. It is the one behaviour in this mod that is not in service of anything, which is the whole of its
 *      character, and a gate would have quietly turned it into foraging.</li>
 *  <li><b>A player can use it.</b> The chute is {@link MudChuteBlock}, laid down the bank into the water, with ice's
 *      own friction and a push along its own line. Anything that steps on the top of one goes down it.</li>
 *  </ul>
 *
 *  <h2>Wearing it in</h2>
 *  Each run down converts one more of the blocks along the line to chute and deepens the ones already there. A bank a
 *  family has used all summer is bare mud from the top to the water; one they found last week is a scuff. So the
 *  chute's own {@link MudChuteBlock#WEAR} is a record of how long otters have lived on this stretch of river, which a
 *  player can read off it without being told anything. */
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
        // On its belly, going down: the shove is along the chute and the animal is not allowed to stop until it is in
        // the water, which is what the chute's own friction does for anything else that steps on one.
        mob.setDeltaMovement(mob.getDeltaMovement().add(downhill.getStepX()*SHOVE,-.03,downhill.getStepZ()*SHOVE));
        if(++timer<RUN_TICKS&&!mob.isInWater()) return;
        timer=0;
        run++;
        walk.begin(mob.tickCount);
    }

    /** Lays and deepens the chute: from the top of the bank, down the line, following the ground until the water. */
    private void wear(ServerLevel level,BlockPos top) {
        var at=top;
        for(int step=0;step<=RUN_MOST+DROP_MOST;step++) {
            var state=level.getBlockState(at);
            if(level.getFluidState(at).is(FluidTags.WATER)) break;
            if(MudChuteBlock.wearable(state)||state.getBlock() instanceof MudChuteBlock) {
                var worn=MudChuteBlock.worn(state,downhill);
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
        if(!MudChuteBlock.wearable(level.getBlockState(top))
                &&!(level.getBlockState(top).getBlock() instanceof MudChuteBlock)) return null;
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
