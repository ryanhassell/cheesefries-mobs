package org.realisticworldgen.fabric.mob;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** A YOUNG ANIMAL KEEPING UP WITH ITS MOTHER. Vanilla's own follow-parent goal looks for any adult of the kind within
 *  eight blocks and gives up past that, which leaves a bear cub standing in the wood while its mother walks off -- the
 *  one thing a cub never does. This follows ONE animal, the one the young one knows as its mother (the animal says who,
 *  so a cub can remember her by her UUID across a save), from further off, hurrying when it has fallen well behind.
 *  It starts at {@code start} blocks and settles again at {@code settle}, so a cub trots up, stops at her flank, and is
 *  free to do its own business there. */
public final class FollowMotherGoal extends Goal {
    private final PathfinderMob mob;
    private final Supplier<LivingEntity> mother;
    private final double start,settle,speed,hurry,lead;
    private LivingEntity following;
    private Predicate<LivingEntity> recheck;
    private int repath;
    /** A countdown between looks, never {@code tickCount % n}: the goal selector only asks canUse on every other
     *  tick, on a parity fixed by the entity id, so a modulo of an even number never came round for half the animals
     *  in a world -- measured: every odd-numbered bear never lay down. */
    private int look;

    public FollowMotherGoal(PathfinderMob mob,Supplier<LivingEntity> mother,double start,double settle,double speed,double hurry) {
        this(mob,mother,start,settle,speed,hurry,0);
    }
    /** As above, with a LEAD: the calf settles {@code lead} blocks AHEAD of its mother along the way she faces, not at her flank (the white
     *  rhinoceros calf runs in front of its cow). A lead of 0 is the plain goal. */
    public FollowMotherGoal(PathfinderMob mob,Supplier<LivingEntity> mother,double start,double settle,double speed,double hurry,double lead) {
        this.mob=mob;this.mother=mother;this.start=start;this.settle=settle;this.speed=speed;this.hurry=hurry;this.lead=lead;
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.LOOK));
    }

    /** The point the young one keeps to: the mother's own place, or {@code lead} blocks ahead of her along her facing. Pure. */
    public static double[] anchor(double x,double z,float yawDegrees,double lead) {
        double yaw=Math.toRadians(yawDegrees);
        return new double[]{x-Math.sin(yaw)*lead,z+Math.cos(yaw)*lead};
    }
    private double[] anchorOf(LivingEntity who) {return anchor(who.getX(),who.getZ(),who.getYRot(),lead);}
    private double gap(LivingEntity who) {
        double[] a=anchorOf(who);
        double dx=a[0]-mob.getX(),dz=a[1]-mob.getZ(),dy=who.getY()-mob.getY();
        return dx*dx+dy*dy+dz*dz;
    }
    @Override public boolean canUse() {
        if(mob.level().isClientSide()||--look>0) return false;
        look=3;
        following=mother.get();
        return following!=null&&following.isAlive()&&gap(following)>start*start;
    }
    /** A running follow may need to pause without repeating the search for a nearby adult. */
    public FollowMotherGoal recheckMother(Predicate<LivingEntity> test) {recheck=test;return this;}
    @Override public boolean canContinueToUse() {
        return following!=null&&following.isAlive()&&gap(following)>settle*settle
                &&mob.distanceToSqr(following)<48*48&&(recheck==null||recheck.test(following));
    }
    @Override public void start() {repath=0;}
    @Override public void stop() {following=null;mob.getNavigation().stop();}
    @Override public void tick() {
        if(recheck!=null&&!canContinueToUse()) {mob.getNavigation().stop();return;}
        mob.getLookControl().setLookAt(following,20,20);
        if(--repath>0) return;
        repath=8;
        double d=mob.distanceTo(following);
        double rate=d>start*2.5?hurry:speed;
        if(lead<=0) mob.getNavigation().moveTo(following,rate);
        else {double[] a=anchorOf(following);mob.getNavigation().moveTo(a[0],following.getY(),a[1],rate);}
    }
}
