package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.function.Supplier;

/** BIG FAUNA BF-B3 (1.4). THE LEAP, as a goal: where the animal means to go (the quarry it is rushing, the ledge it is making for)
 *  lies across a gap or up a step that a walk cannot do, and is within {@link SnowLeopardLeap}'s reach (4 across, 2 up): it springs.
 *  The goal holds only the JUMP flag, so a stalk or a walk to a ledge goes on beside it and is not cut off.
 *
 *  <p>Cheap: a countdown, then (only when a destination exists, 1.8 to 4 blocks off, in power, and on the ground) one path request
 *  every {@link #LOOK_EVERY} ticks. The plan is {@link SnowLeopardLeap#plan}. */
public final class SnowLeopardLeapGoal extends Goal {
    /** Ticks between two looks, the cool-down after a leap, and the most ticks one leap is followed. */
    public static final int LOOK_EVERY=8,COOLDOWN=50,FLIGHT_MAX=45;

    /** What the entity shows while it flies: a leap, or a pounce when the destination is its quarry. */
    public interface Leaper {
        void leaping(boolean on,boolean pounce);
    }

    private final PathfinderMob mob;
    private final Supplier<Vec3> destination;
    private final Supplier<Boolean> pouncing;
    private final Leaper leaper;
    private int look,cool,flying;
    private SnowLeopardLeap.Plan plan;
    private Vec3 aim;
    private boolean pounce;

    public SnowLeopardLeapGoal(PathfinderMob mob,Supplier<Vec3> destination,Supplier<Boolean> pouncing,Leaper leaper) {
        this.mob=mob;this.destination=destination;this.pouncing=pouncing;this.leaper=leaper;
        look=mob.getRandom().nextInt(LOOK_EVERY);
        setFlags(EnumSet.of(Flag.JUMP));
    }

    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public boolean canUse() {
        if(cool>0) {cool--;return false;}
        if(--look>0) return false;
        look=LOOK_EVERY;
        if(!mob.onGround()||mob.isBaby()||mob.isInWater()) return false;
        var to=destination.get();
        if(to==null) return false;
        double dx=to.x-mob.getX(),dz=to.z-mob.getZ();
        double across=Math.hypot(dx,dz),up=to.y-mob.getY();
        if(!SnowLeopardLeap.possible(across,up)||across<SnowLeopardLeap.MIN_ACROSS) return false;
        // The path request is the only costly thing here, and it is made only for a destination already in power.
        var path=mob.getNavigation().createPath(BlockPos.containing(to.x,to.y,to.z),1);
        int nodes=path==null||!path.canReach()?-1:path.getNodeCount();
        if(!SnowLeopardLeap.worthIt(across,up,nodes)) return false;
        plan=SnowLeopardLeap.plan(across,up);
        if(plan==null) return false;
        aim=to;
        pounce=pouncing.get();
        return true;
    }
    @Override public boolean canContinueToUse() {
        return plan!=null&&flying<FLIGHT_MAX&&(flying<3||!mob.onGround());
    }
    @Override public void start() {
        flying=0;
        double dx=aim.x-mob.getX(),dz=aim.z-mob.getZ();
        double len=Math.max(1e-6,Math.hypot(dx,dz));
        mob.getNavigation().stop();
        mob.setDeltaMovement(dx/len*plan.horizontal(),plan.vertical(),dz/len*plan.horizontal());
        mob.getLookControl().setLookAt(aim.x,aim.y,aim.z);
        leaper.leaping(true,pounce);
    }
    @Override public void tick() {
        flying++;
        // Face the landing all the way down; the launch speed carries it.
        if(aim!=null) mob.getLookControl().setLookAt(aim.x,aim.y,aim.z);
    }
    @Override public void stop() {
        leaper.leaping(false,false);
        plan=null;aim=null;
        cool=COOLDOWN;
    }
}
