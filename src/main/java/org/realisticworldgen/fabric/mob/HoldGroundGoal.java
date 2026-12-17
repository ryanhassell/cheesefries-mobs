package org.realisticworldgen.fabric.mob;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/** R366. Stands its ground and displays when it cannot get away: a crab's claws up, a badger's back arched, a musk ox's
 *  horns down. The animal's threat, not its attack -- this goal never strikes; an animal that also fights adds a
 *  vanilla melee goal below it.
 *
 *  WHAT "CORNERED" MEANS is the whole of this goal, and it is not a wall behind the animal. It is that the thing the
 *  animal would normally do has failed: the flee goal found nowhere to go, or it went somewhere and the threat is still
 *  as close as it was. So the goal is given the question rather than guessing at it -- the usual caller hands it the
 *  flee goal's own answer -- and it holds for a while after, because an animal that has decided to fight does not
 *  reconsider every tick. */
public class HoldGroundGoal extends Goal {
    private final PathfinderMob mob;
    private final double cornered;
    private final Predicate<Entity> feared;
    private final BooleanSupplier escapable;
    /** How long the display is held once it starts, and how long the animal stays wary after the threat leaves. */
    private final int hold;
    private Entity threat;
    private int held;
    private double wasAway;

    /** @param cornered how close something has to be for the animal to stop running and turn.
     *  @param escapable answers whether the animal has somewhere to go; false means cornered. */
    public HoldGroundGoal(PathfinderMob mob,double cornered,int hold,BooleanSupplier escapable,Predicate<Entity> feared) {
        this.mob=mob;this.cornered=cornered;this.hold=hold;this.escapable=escapable;this.feared=feared;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
    }
    public HoldGroundGoal(PathfinderMob mob,double cornered,int hold,BooleanSupplier escapable) {
        this(mob,cornered,hold,escapable,MobBehaviour.A_BODY_COMING);
    }

    @Override public boolean canUse() {
        threat=MobBehaviour.feared(mob,cornered,feared);
        if(threat==null) return false;
        // Nowhere to run, or running has not helped: the animal is not getting further away than it was.
        double away=threat.distanceToSqr(mob);
        boolean gaining=away<=wasAway+.02;
        wasAway=away;
        return !escapable.getAsBoolean()||gaining&&away<cornered*cornered*.45;
    }
    @Override public boolean canContinueToUse() {
        if(held>0) return true;
        return threat!=null&&threat.isAlive()&&threat.distanceToSqr(mob)<cornered*cornered*1.6;
    }
    @Override public boolean isInterruptable() {return false;}
    @Override public void start() {
        held=hold;
        mob.getNavigation().stop();
        if(mob instanceof MobBehaviour.Displays displays) displays.setDisplaying(true);
        if(mob instanceof MobBehaviour.Alarmable alarmable) alarmable.setAlarm(true);
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void tick() {
        if(held>0) held--;
        mob.getNavigation().stop();
        // It backs up a step rather than standing dead still: a threat display is held facing the thing, giving ground
        // slowly, which is what the animal does and what reads as nerve rather than as a frozen model.
        if(threat!=null&&threat.isAlive()) {
            MobBehaviour.face(mob,threat);
            if(threat.distanceToSqr(mob)<cornered*cornered*.16&&mob.tickCount%6==0) {
                double dx=mob.getX()-threat.getX(),dz=mob.getZ()-threat.getZ(),d=Math.sqrt(dx*dx+dz*dz);
                if(d>.01) mob.setDeltaMovement(mob.getDeltaMovement().add(dx/d*.02,0,dz/d*.02));
            }
        }
    }
    @Override public void stop() {
        held=0;threat=null;wasAway=0;
        if(mob instanceof MobBehaviour.Displays displays) displays.setDisplaying(false);
        if(mob instanceof MobBehaviour.Alarmable alarmable) alarmable.setAlarm(false);
    }
}
