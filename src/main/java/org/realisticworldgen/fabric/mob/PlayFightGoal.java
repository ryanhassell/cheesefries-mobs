package org.realisticworldgen.fabric.mob;

import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/** TWO YOUNG ANIMALS WRESTLING. Bear cubs spend a startling share of their waking time play-fighting -- reared up on
 *  each other, swatting, mouthing, rolling -- and it is the thing that makes a sow with cubs a scene rather than three
 *  animals walking in a line. This finds another young one of the same kind within {@link #LOOK} blocks, closes on it,
 *  and faces it off for a bout, with the work set to {@link MobBehaviour.Doing#PLAY} and the phase running through the
 *  bout so a model can put the rears and the swats on it. The partner, running the same goal, answers in kind; a
 *  partner busy with something else simply gets swatted at, which is also true to life. No damage is done. */
public final class PlayFightGoal extends Goal {
    public static final double LOOK=7,CLOSE=1.6;
    public static final int SHORTEST=100,LONGEST=220,COOL=260;

    private final PathfinderMob mob;
    private final MobBehaviour.Busy busy;
    private final double speed;
    private final BooleanSupplier willing;
    private Predicate<PathfinderMob> safe=animal->true;
    private PathfinderMob partner;
    private int timer,length,walking;
    private long last=Long.MIN_VALUE/2;
    /** A countdown between looks, never {@code tickCount % n}: the goal selector only asks canUse on every other
     *  tick, on a parity fixed by the entity id, so a modulo of an even number never came round for half the animals
     *  in a world -- measured: every odd-numbered bear never lay down. */
    private int look;

    public PlayFightGoal(PathfinderMob mob,MobBehaviour.Busy busy,double speed,BooleanSupplier willing) {
        this.mob=mob;this.busy=busy;this.speed=speed;this.willing=willing;
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.LOOK));
    }
    /** Species may veto play for either participant without rerolling their willingness. */
    public PlayFightGoal whileSafe(Predicate<PathfinderMob> safe) {this.safe=safe;return this;}

    @Override public boolean canUse() {
        if(mob.level().isClientSide()||!mob.isBaby()) return false;
        if(mob.tickCount-last<COOL||--look>0) return false;
        look=10;
        if(!safe.test(mob)||!willing.getAsBoolean()||mob.getRandom().nextInt(2)!=0) return false;
        partner=null;
        for(var other:mob.level().getEntitiesOfClass(PathfinderMob.class,mob.getBoundingBox().inflate(LOOK),
                e->e!=mob&&e.isBaby()&&e.getType()==mob.getType()&&e.isAlive()&&safe.test(e))) {partner=other;break;}
        return partner!=null;
    }
    @Override public boolean canContinueToUse() {
        return partner!=null&&partner.isAlive()&&timer<length&&walking<120&&mob.distanceToSqr(partner)<LOOK*LOOK*2
                &&safe.test(mob)&&safe.test(partner);
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void start() {timer=0;walking=0;length=SHORTEST+mob.getRandom().nextInt(LONGEST-SHORTEST);}
    @Override public void stop() {
        if(partner==null)return;
        last=mob.tickCount+mob.getRandom().nextInt(COOL);partner=null;
        busy.setDoing(MobBehaviour.Doing.IDLE);busy.setDoingPhase(0);mob.getNavigation().stop();
    }
    @Override public void tick() {
        // The selector can run another tick between continuation checks, including a shove.
        if(partner==null||!safe.test(mob)||!safe.test(partner)) {stop();return;}
        MobBehaviour.face(mob,partner);
        if(mob.distanceTo(partner)>CLOSE+mob.getBbWidth()) {
            walking++;
            if(mob.getNavigation().isDone()||walking%10==0) mob.getNavigation().moveTo(partner,speed);
            return;
        }
        mob.getNavigation().stop();
        busy.setDoing(MobBehaviour.Doing.PLAY);
        busy.setDoingPhase(timer/(float)length);
        timer++;
        // A shove now and then, so the pair scuffle about the ground rather than standing locked together.
        if(timer%23==0) {
            double dx=partner.getX()-mob.getX(),dz=partner.getZ()-mob.getZ(),d=Math.max(.1,Math.sqrt(dx*dx+dz*dz));
            partner.push(dx/d*.12,0,dz/d*.12);
        }
    }
}
