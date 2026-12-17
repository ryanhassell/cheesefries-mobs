package org.realisticworldgen.fabric.mob;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.function.Consumer;

/** R321, R366, FR-B1. ROLLING A BALL IN A STRAIGHT LINE, FOREVER, AND STOPPING BESIDE IT TO REST.
 *
 *  FR-B1 (user, 2026-10-27: "get rid of the poop block, just have it always roll"): the beetle ALWAYS has its ball. There
 *  is no pat to find, no cutting the ball out of one and no burying it, and so the goal writes no block at all. It
 *  alternates two things: it ROLLS the ball a few blocks along a bearing it holds, and it IDLES beside the ball for a
 *  while, and then it takes a new bearing.
 *
 *  <h2>The straight line is the point, and it is NOT pathfinding</h2>
 *  A real dung beetle takes a bearing off the sky and holds it. So the roll does not use the navigation at all: the
 *  goal takes a bearing and drives the body along it with {@link PathfinderMob#setDeltaMovement}, climbing what it can
 *  climb. It gives up on the bearing only when it is truly stopped (a wall it has failed to climb for {@link #STUCK}
 *  ticks, or water) and then it takes a NEW bearing rather than steering round.
 *
 *  <h2>Cheap</h2>
 *  Rolling is arithmetic and two block reads a tick. Nothing here scans an area. */
public final class RollBallGoal extends Goal {
    /** What the beetle is doing. Public because the model draws one pose per phase. */
    public enum Phase {IDLE,ROLL}

    /** How far one roll runs before the beetle rests, in blocks (the low end and the spread), and the longest it will
     *  spend trying. */
    public static final double ROLL_MIN=3,ROLL_SPREAD=6;
    public static final int ROLL_LIMIT=500;
    /** How long it rests beside the ball between rolls, in ticks (the low end and the spread). */
    public static final int IDLE_MIN=50,IDLE_SPREAD=110;
    /** How hard it pushes. The step height a rolling beetle needs is the STEP_HEIGHT attribute on the animal itself. */
    public static final double PUSH=.04;
    /** How long it may make no headway before it takes a new bearing rather than steering round. */
    public static final int STUCK=26;

    private final PathfinderMob mob;
    private final Consumer<Phase> phased;

    private Phase phase=Phase.IDLE;
    private double bearingX=1,bearingZ,rolled,lastX,lastZ,legLength;
    private int timer,stuck,rolling;

    public RollBallGoal(PathfinderMob mob,Consumer<Phase> phased) {
        this.mob=mob;this.phased=phased;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
    }

    @Override public boolean canUse() {return !mob.level().isClientSide();}
    @Override public boolean canContinueToUse() {return true;}
    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public void start() {
        // A wary freeze (a higher goal) can interrupt this one, so a restart always begins with a rest.
        beginIdle();
    }
    @Override public void stop() {
        mob.getNavigation().stop();
        phase=Phase.IDLE;phased.accept(phase);
    }

    @Override public void tick() {
        if(phase==Phase.ROLL) roll(); else idle();
    }

    private void beginIdle() {
        phase=Phase.IDLE;
        timer=IDLE_MIN+mob.getRandom().nextInt(IDLE_SPREAD);
        phased.accept(phase);
    }
    private void idle() {
        mob.getNavigation().stop();
        mob.setDeltaMovement(mob.getDeltaMovement().multiply(.5,1,.5));
        if(--timer>0) return;
        takeBearing();
        legLength=ROLL_MIN+mob.getRandom().nextDouble()*ROLL_SPREAD;
        rolled=0;rolling=0;stuck=0;
        phase=Phase.ROLL;phased.accept(phase);
    }

    /** A bearing of its own, held until this roll ends. */
    private void takeBearing() {
        double angle=mob.getRandom().nextDouble()*Math.PI*2;
        bearingX=Math.cos(angle);bearingZ=Math.sin(angle);
        lastX=mob.getX();lastZ=mob.getZ();
    }

    private void roll() {
        mob.getNavigation().stop();
        // The body faces the way it is going; the model turns the animal round on top of that, because a beetle pushes
        // a ball with its hind legs and goes backwards. What is set here is the direction of travel.
        float yaw=(float)(Mth.atan2(bearingZ,bearingX)*(180/Math.PI))-90;
        mob.setYRot(yaw);mob.yBodyRot=yaw;mob.yHeadRot=yaw;
        mob.getLookControl().setLookAt(mob.getX()+bearingX*4,mob.getEyeY(),mob.getZ()+bearingZ*4);
        var move=mob.getDeltaMovement();
        mob.setDeltaMovement(bearingX*PUSH+move.x*.55,move.y,bearingZ*PUSH+move.z*.55);
        if(mob.horizontalCollision&&mob.onGround()) mob.getJumpControl().jump();
        double moved=Math.hypot(mob.getX()-lastX,mob.getZ()-lastZ);
        rolled+=moved;
        lastX=mob.getX();lastZ=mob.getZ();
        stuck=moved<.008?stuck+1:0;
        if(stuck>=STUCK) {takeBearing();stuck=0;}
        // Water ends the roll where it is; so does having rolled the leg, or the time limit.
        if(mob.isInWater()||++rolling>ROLL_LIMIT||rolled>=legLength) beginIdle();
    }

    /** What the animal is doing, for the model. */
    public Phase phase() {return phase;}
    /** Which way the ball is being rolled. */
    public Vec3 bearing() {return new Vec3(bearingX,0,bearingZ);}
}
