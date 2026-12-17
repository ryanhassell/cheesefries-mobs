package org.realisticworldgen.fabric.mob;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.function.Predicate;

/** R312, R366. The other answer to a pack: the herd comes APART and every animal runs.
 *
 *  This is not vanilla's {@code PanicGoal} and it is not {@link FleeToWaterGoal}, and the difference is the whole point
 *  of writing it. A panicking animal runs from the thing; a SCATTERING herd runs from the thing AND from itself. The
 *  second half is what a wolf pack is actually defeating when it hunts deer -- a herd that stayed together would be a
 *  wall, so it does not stay together, and the reason a pack singles an animal out is that the herd has just handed it
 *  one. Run the two terms together and a reindeer herd bursts like a shell; drop the second and it streams away in a
 *  line, which is a different animal.
 *
 *  It is also why {@link HerdRingGoal} and this goal are a matched pair rather than one goal with a flag: a ring is a
 *  change of FACING round a middle that is held, and a scatter is the middle being abandoned. */
public class ScatterGoal extends Goal {
    private final PathfinderMob mob;
    private final double speed,frightened;
    private final Predicate<Entity> feared;
    /** How long an animal keeps running after it has lost sight of what frightened it. A deer that stops the instant
     *  the wolf is behind a tree reads as a machine; one that runs another ten seconds reads as a deer. */
    private final int runsOn;

    private Entity threat;
    private double toX,toY,toZ;
    private int running,look;
    /** How far the herd's own middle pushes this animal, which is the scatter half. Zero while nothing is coming. */
    private double burst;

    public ScatterGoal(PathfinderMob mob,double speed,double frightened,int runsOn,Predicate<Entity> feared) {
        this.mob=mob;this.speed=speed;this.frightened=frightened;this.runsOn=runsOn;this.feared=feared;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    /** Whether this animal is running at this moment, for its own render state to read. */
    public boolean running() {return running>0;}

    @Override public boolean canUse() {
        if(look>0&&running<=0) {look--;return false;}
        look=MobBehaviour.SEARCH_EVERY/4;
        threat=MobBehaviour.feared(mob,frightened,feared);
        if(threat==null) return running>0&&choose();
        return choose();
    }
    @Override public boolean canContinueToUse() {
        return running>0&&!mob.getNavigation().isDone();
    }
    @Override public boolean isInterruptable() {return false;}
    @Override public void start() {
        running=runsOn;
        mob.getNavigation().moveTo(toX,toY,toZ,speed);
    }
    @Override public boolean requiresUpdateEveryTick() {return false;}
    @Override public void tick() {
        if(running>0) running--;
        if(threat!=null&&threat.isAlive()&&threat.distanceToSqr(mob)<frightened*frightened) running=runsOn;
        if(mob.getNavigation().isDone()&&running>0&&choose()) mob.getNavigation().moveTo(toX,toY,toZ,speed);
    }
    @Override public void stop() {threat=null;running=0;burst=0;}

    /** Somewhere to run: away from the threat, and away from the herd. The two are added as vectors and the result is
     *  handed to vanilla's own position finder, so the animal runs over ground it can actually cross rather than into
     *  the first cliff on that bearing. */
    private boolean choose() {
        double awayX=0,awayZ=0;
        if(threat!=null) {
            awayX=mob.getX()-threat.getX();awayZ=mob.getZ()-threat.getZ();
            double d=Math.sqrt(awayX*awayX+awayZ*awayZ);
            if(d>.01) {awayX/=d;awayZ/=d;}
        }
        // THE SCATTER. The herd's middle is read on the search clock, and every animal takes a bearing off it as well
        // as off the wolf -- so two reindeer on opposite sides of the herd run in opposite directions, which is what
        // makes a herd come apart instead of streaming away in one line.
        double cx=0,cz=0;int count=0;
        for(var entity:mob.level().getEntities(mob,mob.getBoundingBox().inflate(14),
                e->e instanceof net.minecraft.world.entity.LivingEntity other&&MobBehaviour.sameKind(mob,other))) {
            cx+=entity.getX();cz+=entity.getZ();count++;
        }
        if(count>0) {
            cx/=count;cz/=count;
            double dx=mob.getX()-cx,dz=mob.getZ()-cz,d=Math.sqrt(dx*dx+dz*dz);
            // An animal standing exactly on the middle has no bearing of its own, so it is given one rather than left
            // to run with the crowd: that animal is the one a pack takes.
            if(d<.5) {double a=mob.getRandom().nextDouble()*Math.PI*2;dx=Math.cos(a);dz=Math.sin(a);d=1;}
            burst=.75;
            awayX+=dx/d*burst;awayZ+=dz/d*burst;
        }
        double d=Math.sqrt(awayX*awayX+awayZ*awayZ);
        if(d<.01) return false;
        // Handed to vanilla's own finder as a bearing to run ALONG, inside a quarter turn either side of it, so the
        // animal crosses ground it can actually cross instead of running at the first cliff on that line.
        var to=DefaultRandomPos.getPosTowards(mob,17,8,
                new Vec3(mob.getX()+awayX/d*17,mob.getY(),mob.getZ()+awayZ/d*17),Math.PI*.45);
        if(to==null) return false;
        toX=to.x;toY=to.y;toZ=to.z;
        return true;
    }
}
