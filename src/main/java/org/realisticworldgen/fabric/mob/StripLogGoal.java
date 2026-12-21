package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import org.realisticworldgen.fabric.BeaverForestry;
import org.realisticworldgen.fabric.BeaverWorks;
import org.realisticworldgen.fabric.StripMap;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** RIVER-LIFE 3.11 (RL-21), THE BARK COMES OFF. Between the felling and the hauling: a beaver sits on a lying trunk its
 *  colony felled and gnaws the bark off it, a log at a time, and only then is that log wood for the dam. The bark is food;
 *  the stripped wood is building material.
 *
 *  The goal picks the nearest ledger-listed lying log that is not stripped yet ({@link BeaverWorks#findUnstripped}), walks
 *  to it, and works in the {@code gnaw} pose for {@link #STRIP_TICKS} ticks with a bite on the same beat the felling uses
 *  ({@link GnawTreeGoal#BITE_EVERY}, the beat the client hangs its chips off). Then the log becomes its stripped form on
 *  the same axis, with nought or one layer of chips beside it, and the ledger's mask records the bit
 *  ({@link BeaverForestry#stripAt}). Only {@code gnaw}, {@code idle} and the walk are used: no pose is new.
 *
 *  A player's lying logs are never listed, so they are never stripped; with {@code mob_griefing} or the
 *  {@code beaver_forestry} rule off the goal never starts. Cheap: one search per thought (every {@link #THINK_EVERY}
 *  ticks, only while the colony wants wood) and one block read per tick while it works. */
public final class StripLogGoal extends Goal {
    /** Ticks of gnawing one log: seven seconds. */
    public static final int STRIP_TICKS=140;
    /** How often it looks for an unstripped log, how far from where it last worked, and how long it will walk to one. */
    public static final int THINK_EVERY=40,RANGE=WorksGoal.LOG_RANGE,WALK_TICKS=400;
    /** How long an unreachable log stays refused, in ticks. */
    private static final int REFUSED_FOR=1200;

    private final PathfinderMob mob;
    private final MobBehaviour.Busy busy;
    private final double speed;
    private final BooleanSupplier wanted;
    private final Supplier<long[]> colonies;
    private final Supplier<BlockPos> near;
    private final HashMap<Long,Long> refused=new HashMap<>();
    private BlockPos target;
    private int think,timer,walked;

    /** @param wanted whether the colony wants wood now (working hours, something left to build)
     *  @param colonies the ledger keys this colony felled under (its dam keystone, the region it wandered in)
     *  @param near where its logs lie (the last tree it felled or hauled from), or null */
    public StripLogGoal(PathfinderMob mob,MobBehaviour.Busy busy,double speed,BooleanSupplier wanted,Supplier<long[]> colonies,
                        Supplier<BlockPos> near) {
        this.mob=mob;this.busy=busy;this.speed=speed;this.wanted=wanted;this.colonies=colonies;this.near=near;
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.LOOK));
    }

    @Override public boolean canUse() {
        if(mob.level().isClientSide()||!wanted.getAsBoolean()) return false;
        var level=(ServerLevel)mob.level();
        if(!BeaverForestry.mayStrip(level)) return false;
        if(--think>0) return false;
        think=THINK_EVERY;
        var from=near.get()!=null?near.get():mob.blockPosition();
        long now=level.getGameTime();
        var found=BeaverWorks.findUnstripped(level,BeaverWorks.fellingsOf(level,colonies.get()),from,RANGE);
        if(found==null&&near.get()!=null) found=BeaverWorks.findUnstripped(level,BeaverWorks.fellingsOf(level,colonies.get()),mob.blockPosition(),RANGE);
        if(found==null||refused.getOrDefault(found.asLong(),0L)>now) return false;
        target=found;
        return true;
    }
    @Override public boolean canContinueToUse() {
        return targetReady()&&wanted.getAsBoolean()&&BeaverForestry.mayStrip((ServerLevel)mob.level())&&unstripped(target);
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {timer=0;walked=0;busy.setDoing(MobBehaviour.Doing.IDLE);}
    @Override public void stop() {
        target=null;timer=0;walked=0;
        busy.setDoing(MobBehaviour.Doing.IDLE);busy.setDoingPhase(0);mob.getNavigation().stop();
    }

    private boolean targetReady() {
        return target!=null&&mob.level().getChunkSource().getChunkNow(target.getX()>>4,target.getZ()>>4)!=null;
    }
    private boolean unstripped(BlockPos at) {
        var state=mob.level().getBlockState(at);
        return BeaverWorks.lyingLog(mob.level(),at)&&StripMap.strippable(state);
    }

    @Override public void tick() {
        if(target==null) return;
        // An unload can precede a reduced selector tick that skips the usual continuation check.
        if(!targetReady()) {mob.getNavigation().stop();target=null;return;}
        var level=(ServerLevel)mob.level();
        mob.getLookControl().setLookAt(target.getX()+.5,target.getY()+.5,target.getZ()+.5);
        if(!mob.blockPosition().closerThan(target,WorksGoal.REACH)) {
            if(WorksGoal.approach(mob.isBaby(),walked)==WorksGoal.Walk.PATH&&mob.getNavigation().isDone())
                mob.getNavigation().moveTo(target.getX()+.5,target.getY(),target.getZ()+.5,speed);
            busy.setDoing(MobBehaviour.Doing.IDLE);
            if(++walked>WALK_TICKS) {
                // It cannot get there: leave the log alone for a while rather than stand and push at it.
                if(refused.size()>64) refused.clear();
                refused.put(target.asLong(),level.getGameTime()+REFUSED_FOR);
                target=null;
            }
            return;
        }
        mob.getNavigation().stop();
        busy.setDoing(MobBehaviour.Doing.GNAW);
        busy.setDoingPhase(timer/(float)STRIP_TICKS);
        if(timer%GnawTreeGoal.BITE_EVERY==0) level.playSound(null,target,org.realisticworldgen.fabric.AtmosphereContent.voice("beaver","gnaw"),
                SoundSource.NEUTRAL,.48F,.92F+mob.getRandom().nextFloat()*.16F);
        if(++timer<STRIP_TICKS) return;
        timer=0;
        // The last look: the colony's own log, still lying, and the rules still on.
        if(BeaverForestry.mayStrip(level)) BeaverForestry.stripAt(level,BeaverForestry.ledger(level),colonies.get(),target,mob.getRandom());
        target=null;
    }
}
