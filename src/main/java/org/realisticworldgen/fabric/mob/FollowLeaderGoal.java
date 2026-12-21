package org.realisticworldgen.fabric.mob;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;

import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.UUID;
import java.util.function.UnaryOperator;

/** R366. Follows one of its own kind rather than the herd's average: a duckling behind its mother, a train of ducklings
 *  behind each other, a young otter behind an adult, a calf behind a cow.
 *
 *  It is a LINE, not a cloud, which is why it is a separate goal from {@link HerdRingGoal}. Each animal picks the
 *  nearest of its kind that is not already following it, prefers an adult, and keeps a set distance behind it, so a
 *  family strings out along its own path instead of clumping round one point. The chosen leader is held for a while
 *  even when a nearer one appears, because an animal that re-chooses every tick weaves. */
public class FollowLeaderGoal extends Goal {
    private final PathfinderMob mob;
    private final double speed,look,keepBehind;
    /** How long a leader is kept once chosen, and how long before the animal looks for another. */
    private final int loyalty;
    private LivingEntity leader;
    private int kept,search;
    /** R433. A countdown, not {@code tickCount % N}: a goal that does not ask for every tick is ticked on alternate
     *  ticks, chosen by the mob's id, so on half of all animals a test of an even N never came true. */
    private int repath;
    /** R433: whether it follows a leader only when the leader has gone on (see {@link #steady}). */
    private boolean steady,adultLeaders;
    /** A family with dependent young should never trail a wandering pup. */
    public FollowLeaderGoal adultLeaders() {adultLeaders=true;return this;}
    /** BIRDS-NESTS 2.7. The walk to the follower's own point behind the leader. */
    private Spots.Approach approach;

    public FollowLeaderGoal(PathfinderMob mob,double speed,double look,double keepBehind,int loyalty) {
        this.mob=mob;this.speed=speed;this.look=look;this.keepBehind=keepBehind;this.loyalty=loyalty;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }

    /** R433. A LEADER IS FOLLOWED WHEN IT HAS GONE ON, not whenever there is one. Without this the goal starts whenever a
     *  leader is near, finds itself already close enough, stands, and holds the animal's MOVE the whole time -- so
     *  nothing under it (a route, a forage, a wander) can run -- until a goal above takes over for a few ticks and hands
     *  it back: measured by the behaviour harness, a hundred and fifty starts a minute in a herd. Steady, it starts when
     *  the leader is more than half again its keeping distance off, lets go once it has closed to it, and keeps its
     *  leader between runs. Opt in, so an animal whose lane has not asked for it walks as it did. */
    public FollowLeaderGoal steady() {steady=true;return this;}
    private boolean gone(LivingEntity leader) {
        double far=keepBehind*1.8;
        return !steady||leader.distanceToSqr(mob)>far*far;
    }
    // Only a new link can close a loop. Follow the published references at selection time,
    // with a slow and fast cursor so an already cyclic candidate also terminates.
    static <T> boolean circular(T self,T candidate,UnaryOperator<T> next) {
        T slow=candidate,fast=candidate;
        while(fast!=null) {
            if(fast==self)return true;
            fast=next.apply(fast);
            if(fast==null)return false;
            if(fast==self)return true;
            fast=next.apply(fast);
            slow=next.apply(slow);
            if(fast==slow)return true;
        }
        return false;
    }
    private static LivingEntity nextLeader(LivingEntity animal) {
        return animal instanceof Follower follower?follower.leader():null;
    }

    @Override public boolean canUse() {
        if(leader!=null&&leader.isAlive()&&kept>0&&leader.distanceToSqr(mob)<look*look*4) {kept--;return gone(leader);}
        leader=null;
        if(search>0) {search--;return false;}
        search=MobBehaviour.SEARCH_EVERY/2;
        LivingEntity best=null;double closest=look*look;
        for(var entity:mob.level().getEntities(mob,mob.getBoundingBox().inflate(look),
                e->e instanceof LivingEntity other&&MobBehaviour.sameKind(mob,other))) {
            var other=(LivingEntity)entity;
            if((adultLeaders||mob.isBaby())&&other.isBaby()) continue;
            double distance=other.distanceToSqr(mob)*(other.isBaby()?4:1);
            if(distance<closest&&other.isAlive()&&!circular(mob,other,FollowLeaderGoal::nextLeader)) {
                closest=distance;
                best=other;
            }
        }
        if(best==null) return false;
        leader=best;kept=loyalty;
        return gone(leader);
    }
    /** Where one follower aims, pure: behind the leader (against its heading) and to one side, both varied per follower from
     *  its UUID, never at the leader and never the same point as a sibling. */
    static Vec3 followPoint(UUID self,Vec3 leader,Vec3 heading,double keepBehind) {
        return Spots.behind(self,leader,heading,keepBehind*1.4,keepBehind*1.3);
    }
    private Vec3 headingOf(LivingEntity leader) {
        var v=leader.getDeltaMovement();
        if(v.horizontalDistanceSqr()>1e-4) return new Vec3(v.x,0,v.z);
        var look=leader.getLookAngle();
        return new Vec3(look.x,0,look.z);
    }
    /** An animal that will say who it is following, so two of them never take each other as leader. */
    public interface Follower {LivingEntity leader();}

    /** Who this animal is following, for its entity to publish. */
    public LivingEntity leader() {return leader;}
    @Override public boolean canContinueToUse() {
        return leader!=null&&leader.isAlive()&&leader.distanceToSqr(mob)<look*look*4
                &&(!steady||leader.distanceToSqr(mob)>keepBehind*keepBehind);
    }
    @Override public void start() {if(!steady) kept=loyalty;}
    @Override public void tick() {
        if(leader==null) return;
        mob.getLookControl().setLookAt(leader,10,mob.getMaxHeadXRot());
        double distance=leader.distanceToSqr(mob);
        if(distance<keepBehind*keepBehind) {approach=null;mob.getNavigation().stop();return;}
        // Measured: with the old test, every follower with an odd id stood where it was and never followed at all.
        if(--repath<=0) {
            repath=4;
            approach=Spots.approach(mob,followPoint(mob.getUUID(),leader.position(),headingOf(leader),keepBehind),speed);
        }
        if(approach!=null) approach.tick();
    }
    @Override public void stop() {if(!steady) leader=null;approach=null;mob.getNavigation().stop();}
}
