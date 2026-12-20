package org.realisticworldgen.fabric.mob;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** A CALL THAT IS A BEHAVIOUR: the animal stops what it is doing, draws itself up and calls -- a walrus bull's bellow
 *  over the haul-out and his song under the ice in the rut, a stag's roar, a bull's bugle. A call made by the ambient
 *  sound timer is a noise the animal happens to make; this one is something a player SEES done, with a pose held for
 *  the length of it and the sound on its first beat and again at its middle. At most once every {@code cool} ticks, and
 *  only when the animal says it wants to. */
public final class CallGoal extends Goal {
    private final PathfinderMob mob;
    private final BooleanSupplier willing;
    private final int length,cool,chance;
    private final SoundEvent call;
    private final float volume;
    private final Consumer<Float> working;
    private int timer,check;
    private boolean repeat=true;

    /** A long recording can already span both beats of the pose. */
    public CallGoal singleCall() {repeat=false;return this;}
    private long last=Long.MIN_VALUE/2;

    /** @param chance one look in this many (a look every second) turns into a call once the cool-down is over
     *  @param working 0 to 1 through the call, and -1 when it ends */
    public CallGoal(PathfinderMob mob,BooleanSupplier willing,int length,int cool,int chance,SoundEvent call,float volume,
                    Consumer<Float> working) {
        this.mob=mob;this.willing=willing;this.length=length;this.cool=cool;this.chance=chance;this.call=call;
        this.volume=volume;this.working=working;
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.LOOK));
    }
    @Override public boolean canUse() {
        if(mob.level().isClientSide()||mob.tickCount-last<cool||--check>0) return false;
        check=10;
        return willing.getAsBoolean()&&mob.getRandom().nextInt(Math.max(1,chance))==0;
    }
    @Override public boolean canContinueToUse() {return timer<length&&mob.getLastHurtByMob()==null;}
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {timer=0;mob.getNavigation().stop();}
    @Override public void stop() {last=mob.tickCount+mob.getRandom().nextInt(Math.max(1,cool/2));working.accept(-1F);}
    @Override public void tick() {
        mob.setDeltaMovement(mob.getDeltaMovement().multiply(.6,1,.6));
        working.accept(timer/(float)length);
        if(call!=null&&(timer==length/8||repeat&&timer==length*5/8))
            mob.level().playSound(null,mob.getX(),mob.getY(),mob.getZ(),call,SoundSource.NEUTRAL,volume,
                    .85F+mob.getRandom().nextFloat()*.15F);
        timer++;
    }
}
