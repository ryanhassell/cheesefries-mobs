package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;

/** R401. RUNNING UP A TREE, which is the half of the requirement that has to happen before the glide can.
 *
 *  "Bark is a surface it climbs directly, head-up going up and head-down coming down, with the tail counterweighting."
 *  So this is not a jump assist and it is not a ladder: the animal walks to the foot of a real trunk, takes hold of it,
 *  and goes UP the outside of it at a run, and it does the same thing in reverse coming down, facing the ground.
 *
 *  <h2>Who does what</h2>
 *  The goal owns the DECISION -- which trunk, how high, and when to let go -- and the animal owns the PHYSICS, because
 *  {@code onClimbable} is a property of the entity and the vanilla movement code reads it every tick. So the goal sets
 *  {@link Climber#climbing} and the entity's own movement does the rest, exactly the way a spider's does. That split is
 *  also what lets the model know which way up the animal is without the renderer having to guess from its velocity: the
 *  goal says {@link Climber#headDown}, because the goal is the only thing that knows whether this is a trip up or a
 *  trip down.
 *
 *  <h2>What it costs</h2>
 *  The trunk search runs on a cooldown. During a climb only the chosen column needs checking. */
public final class ClimbTrunkGoal extends Goal {
    /** How far it will go looking for a tree, how often it looks, and how tall a trunk it will follow. */
    public static final int RANGE=12,THINK_EVERY=40,TALLEST=30;
    /** How close to the top it stops: a glider launches from the last few logs, not from the very tip. */
    public static final int BELOW_TOP=1;
    /** How long it will spend on one climb before giving up on it. */
    public static final int PATIENCE=200;

    /** What the goal needs of the animal: the two flags the physics and the model read. */
    public interface Climber {
        void climbing(boolean climbing);
        void headDown(boolean down);
        /** The trunk it is on, kept so the glide can launch from the same tree it climbed. */
        void onTrunk(BlockPos trunk);
        BlockPos onTrunk();
    }

    private final PathfinderMob mob;
    private final MobBehaviour.Busy busy;
    private final Climber climber;
    private final double speed;
    /** Whether it wants to be UP at all: set by the animal, because only the animal knows it is night and hungry. */
    private final BooleanSupplier wants;
    private BlockPos trunk,perch;
    private int think,spent;

    public ClimbTrunkGoal(PathfinderMob mob,MobBehaviour.Busy busy,Climber climber,double speed,BooleanSupplier wants) {
        this.mob=mob;this.busy=busy;this.climber=climber;this.speed=speed;this.wants=wants;
        setFlags(EnumSet.of(Goal.Flag.MOVE,Goal.Flag.JUMP));
    }

    @Override public boolean canUse() {
        if(mob.level().isClientSide()||!mob.isAlive()||mob.isPassenger()||!wants.getAsBoolean()) return false;
        if(--think>0) return false;
        think=THINK_EVERY;
        // Already up a tree: nothing to do. The height is measured against the trunk it is on rather than against the
        // world, because "high up" in a valley is not a y coordinate.
        var found=Trees.trunkSpot(mob,RANGE,2);
        if(found==null||!mob.level().isLoaded(found)) return false;
        trunk=found;
        perch=Trees.topOfTrunk(mob.level(),found,TALLEST).below(BELOW_TOP);
        // A stump is not a tree. Three logs is the least that is worth the climb.
        return perch.getY()-found.getY()>=2||perch.getY()-mob.blockPosition().getY()>=3;
    }
    @Override public boolean canContinueToUse() {
        if(trunk==null||perch==null||!trunk.equals(climber.onTrunk())||spent>=PATIENCE
                ||!mob.isAlive()||mob.isPassenger()||!wants.getAsBoolean()) return false;
        var at=mob.blockPosition();
        return at.getY()<perch.getY()&&at.getY()>=trunk.getY()-RANGE
                &&Math.abs(at.getX()-trunk.getX())<=RANGE+2&&Math.abs(at.getZ()-trunk.getZ())<=RANGE+2
                &&mob.level().isLoaded(trunk)&&Trees.barkAt(mob.level(),trunk)&&Trees.barkAt(mob.level(),perch);
    }
    @Override public void start() {
        spent=0;
        climber.headDown(false);
        climber.onTrunk(trunk);
        busy.setDoing(MobBehaviour.Doing.CLIMB);
    }
    @Override public void stop() {
        if(trunk==null) return;
        // Only an actual arrival leaves this tree as a launch point for the next glide.
        var at=mob.blockPosition();
        if(trunk.equals(climber.onTrunk())&&(at.getY()<perch.getY()||at.getY()>perch.getY()+BELOW_TOP
                ||!mob.level().isLoaded(trunk)||!touchingBark(at)))
            climber.onTrunk(null);
        trunk=null;perch=null;
        climber.climbing(false);
        climber.headDown(false);
        busy.setDoing(MobBehaviour.Doing.IDLE);
        busy.setDoingPhase(0);
        mob.getNavigation().stop();
        spent=0;
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public void tick() {
        // A teleport, ride or stay command may happen between selector checks.
        if(!canContinueToUse()) {stop();return;}
        spent++;
        var at=mob.blockPosition();
        // THE APPROACH. Off the tree, this is an ordinary walk to its foot -- a glider on the ground is a glider in
        // trouble and it crosses open ground quickly.
        boolean against=touchingBark(at);
        if(!against) {
            climber.climbing(false);
            busy.setDoing(MobBehaviour.Doing.IDLE);
            if(mob.getNavigation().isDone())
                mob.getNavigation().moveTo(trunk.getX()+.5,trunk.getY(),trunk.getZ()+.5,speed);
            return;
        }
        // ON THE BARK. The flag is what makes the vanilla movement code treat this as a ladder; the push is what makes
        // it a RUN up rather than the slow ladder crawl, because a sugar glider goes up a trunk faster than a player
        // walks. The horizontal term holds it against the trunk so it does not peel off at a knot.
        mob.getNavigation().stop();
        climber.climbing(true);
        climber.headDown(false);
        busy.setDoing(MobBehaviour.Doing.CLIMB);
        busy.setDoingPhase((at.getY()-trunk.getY())/(float)Math.max(1,perch.getY()-trunk.getY()));
        var to=mob.getDeltaMovement();
        double intoX=(trunk.getX()+.5-mob.getX())*.10,intoZ=(trunk.getZ()+.5-mob.getZ())*.10;
        mob.setDeltaMovement(to.x*.6+intoX,.22,to.z*.6+intoZ);
        mob.getLookControl().setLookAt(trunk.getX()+.5,at.getY()+2,trunk.getZ()+.5);
    }

    /** Only contact with the selected column can supply the pull toward that trunk. */
    private boolean touchingBark(BlockPos at) {
        if(Math.abs(at.getX()-trunk.getX())+Math.abs(at.getZ()-trunk.getZ())!=1) return false;
        var hand=new BlockPos(trunk.getX(),at.getY(),trunk.getZ());
        return Trees.barkAt(mob.level(),hand)||Trees.barkAt(mob.level(),hand.above());
    }
}
