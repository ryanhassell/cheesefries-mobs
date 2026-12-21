package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;

/** R333, R257. THE WAVE-WASH: a pod swimming at a floe IN LINE to wash what is lying on it into the water.
 *
 *  This is the single most recognisable thing orcas do and it is entirely a matter of FORM. What makes it read is not
 *  that something falls off the ice -- it is that four animals line up abreast, come in together, turn down at the last
 *  moment and put a wave over the floe. So the goal is written as the run and not as the result:
 *  <ol>
 *  <li>{@link Phase#LINE} -- the pod forms up {@link #RUN_UP} blocks off the floe, ABREAST, each animal at its own
 *      station across the line of the run. This takes as long as it takes and nothing happens during it, which is what
 *      gives a player watching from the ice time to see what is about to happen;</li>
 *  <li>{@link Phase#RUN} -- they come in together, fast, side by side;</li>
 *  <li>{@link Phase#DIVE} -- at the floe's edge they turn DOWN and under it. That is the part that makes the wave:
 *      the water they were pushing keeps going and the animals do not surface on top of the ice;</li>
 *  <li>{@link Phase#WASH} -- the wave. Exposed wild quarry standing on that floe is thrown off it, into the water, away from the
 *      ice, and the pod is on the other side of it.</li>
 *  </ol>
 *
 *  <h2>Never a player, unless a player started it</h2>
 *  R333 is explicit: "They never attack a player unprovoked." A player standing on a floe is therefore NOT washed off
 *  it, however funny that would be, unless the pod is already angry at that player -- which only happens because the
 *  player hit one. The check is one {@code instanceof} and it is the reason this goal takes a {@link #provokedBy}
 *  test rather than deciding for itself.
 *
 *  <h2>Cheap</h2>
 *  One block search, at most once every {@link MobBehaviour#SEARCH_EVERY} ticks and only while there is no run on, in a
 *  box {@link #LOOK} across; only occupied ice gets a lane check. A pod in open water with no ice near it never searches
 *  twice in the same second and finds nothing in a single pass. */
public class WashFloeGoal extends Goal {
    /** How far the pod looks for a floe with something on it, how far off it forms up, and how wide the line is. */
    public static final double LOOK=16,RUN_UP=11,ABREAST=2.6;
    /** How long each phase lasts. The forming up is the long one on purpose. */
    public static final int LINE_TICKS=70,RUN_TICKS=40,DIVE_TICKS=14,WASH_TICKS=16;
    /** How hard the wave throws what it takes, and how far the search reaches up from the water for a floe. */
    public static final double WASH=1.15;
    public static final int ICE_UP=3;
    /** How long the pod leaves a floe alone after a run at it, so one floe is not worked for ever. */
    public static final int COOLDOWN=900;

    public enum Phase {NONE,LINE,RUN,DIVE,WASH}

    private final PathfinderMob mob;
    private final double speed;
    private final BaitBallGoal.Pod pod;
    private final java.util.function.Predicate<LivingEntity> provokedBy;
    private OrcaFloeRun lane;
    private LivingEntity quarry;
    private Phase phase=Phase.NONE;
    private int timer,search,cool;
    private Vec3 order;

    public WashFloeGoal(PathfinderMob mob,double speed,BaitBallGoal.Pod pod,
                        java.util.function.Predicate<LivingEntity> provokedBy) {
        this.mob=mob;this.speed=speed;this.pod=pod;this.provokedBy=provokedBy;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }
    /** Where the pod is in the run, for the model. */
    public Phase phase() {return phase;}

    private boolean ready() {
        return !pod.learner()&&mob.isAlive()&&mob.isInWater()&&!mob.isNoAi()&&!mob.isPassenger()
                &&!mob.isVehicle()&&!mob.mayBeLeashed()&&mob.hurtTime==0&&mob.getScale()==1
                &&!mob.horizontalCollision&&!mob.verticalCollision
                &&(!(mob instanceof BlowGoal.Rises r)||!r.blowGoal().canUse());
    }
    @Override public boolean canUse() {
        if(cool>0) {cool--;return false;}
        if(--search>0) return false;
        search=MobBehaviour.SEARCH_EVERY;
        return ready()&&find();
    }
    private boolean exposed(LivingEntity e) {
        if(!e.isAlive()||e.level()!=mob.level()||e.isInWater()||!e.onGround()||e.isPassenger()||e.isVehicle()
                ||e.getDeltaMovement().y>.05||MobBehaviour.sameKind(e,mob)) return false;
        if(e instanceof Player p) return !p.isCreative()&&!p.isSpectator()&&provokedBy.test(p);
        return e instanceof Mob&&WildPrey.ok(e);
    }
    @Override public boolean canContinueToUse() {
        return lane!=null&&ready()&&(phase==Phase.WASH||
                (exposed(quarry)&&lane.ice().equals(quarry.blockPosition().below())
                        &&OrcaFloeRun.floating(mob.level(),lane.ice())));
    }
    @Override public void start() {
        mob.getNavigation().stop();
        phase=Phase.LINE;timer=0;
    }
    @Override public void stop() {
        phase=Phase.NONE;lane=null;quarry=null;cool=COOLDOWN;
        // A direct SwimControl order survives navigation.stop(). Leave a replacement breath order alone.
        var move=mob.getMoveControl();
        if(order!=null&&move.hasWanted()&&move.getWantedX()==order.x&&move.getWantedY()==order.y
                &&move.getWantedZ()==order.z) move.setWantedPosition(mob.getX(),mob.getY(),mob.getZ(),0);
        order=null;
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}

    private boolean find() {
        List<LivingEntity> candidates=mob.level().getEntitiesOfClass(LivingEntity.class,
                mob.getBoundingBox().inflate(LOOK,ICE_UP+2,LOOK),e->e.getBbWidth()>.4F&&exposed(e));
        for(var candidate:candidates) {
            var under=candidate.blockPosition().below();
            if(!OrcaFloeRun.floating(mob.level(),under)) continue;
            // One stable station per adult. Recomputing it during the run turned the pod back at the lip.
            double x=0,z=0;
            int count=0,index=-1;
            for(var member:pod.pod(LOOK)) {
                if(member.isBaby()) continue;
                if(member==mob) index=count;
                x+=member.getX();z+=member.getZ();count++;
            }
            if(index<0) return false;
            var run=OrcaFloeRun.lane(under,x/count,z/count,(index-(count-1)*.5)*ABREAST);
            if(!run.open(mob.level())) continue;
            lane=run;quarry=candidate;
            return true;
        }
        return false;
    }

    @Override public void tick() {
        // GoalSelector can skip the continuation check on alternate ticks.
        if(phase==Phase.NONE) return;
        if(!canContinueToUse()) {stop();return;}
        Vec3 feet=mob.position();
        var heading=Vec3.directionFromRotation(mob.getXRot(),mob.getYRot());
        var next=lane.advance(mob.level(),phase,++timer,feet,mob.getBoundingBox(),mob.getDeltaMovement(),heading);
        if(next==Phase.NONE) {stop();return;}
        if(next!=phase) {
            if(next==Phase.WASH) wash();
            phase=next;timer=0;
        }
        order=lane.aim(phase,feet);
        // Face the ice together instead of circling the assembly point.
        double pace=lane.pace(phase,feet);
        if(pace==0) mob.setDeltaMovement(mob.getDeltaMovement().scale(.65));
        mob.getMoveControl().setWantedPosition(order.x,order.y,order.z,speed*pace);
    }

    private void wash() {
        var at=Vec3.atCenterOf(lane.ice());
        for(var entity:mob.level().getEntitiesOfClass(LivingEntity.class,
                net.minecraft.world.phys.AABB.ofSize(at,7,4,7),this::exposed)) {
            if(!lane.inWave(entity.position(),entity.getBbWidth())
                    ||!lane.onRim(mob.level(),entity.blockPosition().below())) continue;
            entity.setDeltaMovement(lane.forward().x*WASH,.35,lane.forward().z*WASH);
        }
        mob.playSound(org.realisticworldgen.fabric.AtmosphereContent.voice("orca","blow"),2.2F,.9F);
    }
}
