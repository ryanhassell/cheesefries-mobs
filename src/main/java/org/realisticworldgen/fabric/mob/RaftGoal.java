package org.realisticworldgen.fabric.mob;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;
import java.util.function.Predicate;

/** R296 and anything that rests on the water in company: A RAFT. Sea otters, eiders and scoters, grebes, a penguin group
 *  resting off a colony, gulls on a calm.
 *
 *  A raft is not a herd and not a line. The animals drift loosely together, each keeping a little space round itself,
 *  and one that has drifted out comes back in. So the goal is two rules and a rest: too far from the raft's middle and the
 *  animal paddles back toward it, too close to its nearest neighbour and it eases away, and otherwise it does nothing at
 *  all -- which is most of the time, and is what makes a raft read as a raft rather than a school.
 *
 *  The middle is the mean of the raft members in reach, weighted equally, and a raft grows looser as it grows larger, as
 *  a real one does ({@code loose} plus a little per member). Which animals count as the raft is the caller's test, so a
 *  diving otter or a sleeping one moored in the kelp is not chased round the bay by its kin.
 *
 *  Cheap: one box query every {@code every} ticks while the animal is on the water, and nothing else. */
public class RaftGoal extends Goal {
    private final PathfinderMob mob;
    private final double speed,gather,loose,tight;
    private final int every;
    private final Predicate<Mob> member;
    private double toX,toY,toZ;
    private int wait,going;

    /** @param gather how far away a member of its own kind still counts as the raft, blocks.
     *  @param loose how far from the raft's middle an animal may drift before it paddles back.
     *  @param tight the space it keeps round itself.
     *  @param member which of its own kind count as the raft (and whether THIS animal is rafting at all). */
    public RaftGoal(PathfinderMob mob,double speed,double gather,double loose,double tight,int every,Predicate<Mob> member) {
        this.mob=mob;this.speed=speed;this.gather=gather;this.loose=loose;this.tight=tight;this.every=every;this.member=member;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override public boolean canUse() {
        if(!mob.isInWater()||!member.test(mob)) return false;
        if(wait>0) {wait--;return false;}
        wait=every+mob.getRandom().nextInt(every);
        double sx=0,sz=0,nearest=Double.MAX_VALUE,nx=0,nz=0;int n=0;
        for(var e:mob.level().getEntities(mob,mob.getBoundingBox().inflate(gather,3,gather),
                e->e instanceof Mob m&&MobBehaviour.sameKind(mob,m)&&m.isInWater()&&member.test(m))) {
            sx+=e.getX();sz+=e.getZ();n++;
            double d=e.distanceToSqr(mob);
            if(d<nearest) {nearest=d;nx=e.getX();nz=e.getZ();}
        }
        if(n==0) return false;
        double cx=(sx+mob.getX())/(n+1),cz=(sz+mob.getZ())/(n+1);
        double dx=cx-mob.getX(),dz=cz-mob.getZ(),d=Math.sqrt(dx*dx+dz*dz);
        double reach=loose+.4*Math.sqrt(n);
        if(d>reach) {
            // Back in, to the raft's edge rather than its middle, so the raft does not pile up on one point.
            double in=(d-reach*.6)/d;
            toX=mob.getX()+dx*in;toZ=mob.getZ()+dz*in;
        } else if(nearest<tight*tight) {
            double ax=mob.getX()-nx,az=mob.getZ()-nz,a=Math.max(.05,Math.sqrt(ax*ax+az*az));
            toX=mob.getX()+ax/a*tight*1.2;toZ=mob.getZ()+az/a*tight*1.2;
        } else return false;
        toY=mob.getY();
        return true;
    }
    @Override public boolean canContinueToUse() {return going>0&&!mob.getNavigation().isDone();}
    @Override public void start() {
        going=120;
        mob.getNavigation().moveTo(toX,toY,toZ,speed);
    }
    @Override public void tick() {going--;}
    @Override public void stop() {mob.getNavigation().stop();going=0;}
}
