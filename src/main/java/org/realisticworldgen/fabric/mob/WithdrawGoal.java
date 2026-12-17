package org.realisticworldgen.fabric.mob;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;
import java.util.function.Predicate;

/** R366. Pulls itself into the armour it is already wearing and stops: a hermit crab sealing its shell with a claw, a
 *  turtle drawing in its head and legs, a limpet clamping down, a woodlouse rolling up.
 *
 *  It is the OTHER answer to a threat, and it is not {@link FleeToWaterGoal} and not {@link HoldGroundGoal}. An animal
 *  that runs has somewhere to be; an animal that displays is making a claim it may have to back. An animal that
 *  withdraws has decided that what it is carrying is better than anything it could do, and the whole behaviour is that
 *  it stops -- no path, no facing, no display -- and waits the threat out. A player who has watched one do it learns
 *  that standing still is what gets it to come out again, which is a thing worth learning and is why the goal holds for
 *  a good while after the threat has gone rather than popping open the moment it is alone.
 *
 *  Cheap by construction: one small box query every {@link MobBehaviour#SEARCH_EVERY} ticks while it is out, and while
 *  it is withdrawn it does nothing at all until the hold runs down. */
public class WithdrawGoal extends Goal {
    private final PathfinderMob mob;
    private final double frightened;
    private final int hold;
    private final Predicate<Entity> feared;
    private Entity threat;
    private int held,search;
    /** Set by {@link #strike}: the animal has just been HIT, which is a different trigger from something coming near
     *  and is the one R293's isopod actually has. A crab withdraws because a shadow fell on it; a woodlouse rolls up
     *  because something touched it, and will sit in the open beside a player all day until it does. Both are this
     *  goal -- the difference is one flag, not a second copy of the behaviour. */
    private boolean struck;
    private final boolean onlyStruck;

    /** @param frightened how close something has to come before the animal pulls itself in.
     *  @param hold how long it stays in after the threat has gone: long enough that waiting is a real tactic. */
    public WithdrawGoal(PathfinderMob mob,double frightened,int hold,Predicate<Entity> feared) {
        this(mob,frightened,hold,feared,false);
    }
    /** @param onlyStruck true for an animal that shuts on a BLOW and not on a shadow. It then never searches while it is
     *                    out -- the trigger arrives from {@link #strike} -- and while it is in, the hold is refreshed by
     *                    anything near, so a player who hit one waits it out exactly as if it had shut on his approach. */
    public WithdrawGoal(PathfinderMob mob,double frightened,int hold,Predicate<Entity> feared,boolean onlyStruck) {
        this.mob=mob;this.frightened=frightened;this.hold=hold;this.feared=feared;this.onlyStruck=onlyStruck;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
    }
    public WithdrawGoal(PathfinderMob mob,double frightened,int hold) {
        this(mob,frightened,hold,MobBehaviour.A_BODY_COMING);
    }

    /** Something hit the animal. Called from its damage handler on the server; the goal picks it up on its next test,
     *  which is the same tick or the one after, and nothing else in the animal has to know the goal exists. */
    public void strike() {struck=true;}

    @Override public boolean canUse() {
        if(onlyStruck) {
            if(!struck) return false;
            struck=false;
            threat=MobBehaviour.feared(mob,frightened,feared);
            return true;
        }
        // R433: an animal whose mind is already alarmed asks now, not on the next second's search: the search waited
        // forty ticks between looks, and a player walking up covered the whole of the distance it shuts at inside one.
        if(Mind.of(mob) instanceof Mind mind&&mind.fear()>=.8F) search=0;
        if(--search>0) return false;
        search=MobBehaviour.SEARCH_EVERY;
        threat=MobBehaviour.feared(mob,frightened,feared);
        return threat!=null;
    }
    @Override public boolean canContinueToUse() {return held>0;}
    /** Nothing interrupts it. An animal that has shut its door does not reopen it because it got hungry. */
    @Override public boolean isInterruptable() {return false;}
    @Override public boolean requiresUpdateEveryTick() {return false;}

    @Override public void start() {
        held=hold;
        mob.getNavigation().stop();
        if(mob instanceof MobBehaviour.Withdraws withdraws) withdraws.setWithdrawn(true);
        if(mob instanceof MobBehaviour.Alarmable alarmable) alarmable.setAlarm(true);
    }
    @Override public void tick() {
        mob.getNavigation().stop();
        mob.setDeltaMovement(mob.getDeltaMovement().multiply(.2,1,.2));
        // The hold only runs down while nothing is near, so a player standing over one waits as long as he likes.
        if(--search<=0) {
            search=MobBehaviour.SEARCH_EVERY;
            threat=MobBehaviour.feared(mob,frightened,feared);
        }
        held=threat!=null?hold:held-MobBehaviour.SEARCH_EVERY/4;
    }
    @Override public void stop() {
        held=0;threat=null;struck=false;
        if(mob instanceof MobBehaviour.Withdraws withdraws) withdraws.setWithdrawn(false);
        if(mob instanceof MobBehaviour.Alarmable alarmable) alarmable.setAlarm(false);
    }
    /** Whether the animal is currently shut, which a damage rule reads to say that the armour is doing its job. */
    public boolean withdrawn() {return held>0;}
}
