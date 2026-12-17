package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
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
 *  <li>{@link Phase#WASH} -- the wave. Everything standing on that floe is thrown off it, into the water, away from the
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
 *  box {@link #LOOK} across; after that the run is arithmetic. A pod in open water with no ice near it never searches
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
    private BlockPos floe;
    private LivingEntity quarry;
    private Phase phase=Phase.NONE;
    private int timer,search,cool;
    private Vec3 line;

    public WashFloeGoal(PathfinderMob mob,double speed,BaitBallGoal.Pod pod,
                        java.util.function.Predicate<LivingEntity> provokedBy) {
        this.mob=mob;this.speed=speed;this.pod=pod;this.provokedBy=provokedBy;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }
    /** Where the pod is in the run, for the model. */
    public Phase phase() {return phase;}

    @Override public boolean canUse() {
        if(!mob.isInWater()) return false;
        if(cool>0) {cool--;return false;}
        if(--search>0) return false;
        search=MobBehaviour.SEARCH_EVERY;
        return find();
    }
    @Override public boolean canContinueToUse() {
        return floe!=null&&quarry!=null&&quarry.isAlive()&&mob.isInWater();
    }
    @Override public void start() {
        phase=Phase.LINE;timer=0;
        // The line is across the run: the pod comes in abreast, so each animal needs its own station on that line and
        // the stations have to be the same line for all of them. It is taken from the floe and the pod's own middle.
        var toward=Vec3.atCenterOf(floe).subtract(mob.position());
        line=new Vec3(-toward.z,0,toward.x).normalize();
    }
    @Override public void stop() {
        phase=Phase.NONE;floe=null;quarry=null;cool=COOLDOWN;
        mob.getNavigation().stop();
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}

    /** A floe within reach with something living standing on it. Ice at or just over the waterline, which is what a
     *  floe is: {@link org.realisticworldgen.fabric.PackIceLife}'s sea is full of it and vanilla's frozen ocean has
     *  its own. The quarry is found first, because that is the cheap half -- an entity query rather than a block walk. */
    private boolean find() {
        List<LivingEntity> candidates=mob.level().getEntitiesOfClass(LivingEntity.class,
                mob.getBoundingBox().inflate(LOOK,ICE_UP+2,LOOK),
                e->e.isAlive()&&!e.isInWater()&&e.onGround()&&e.getBbWidth()>.4F&&!MobBehaviour.sameKind(e,mob));
        for(var candidate:candidates) {
            // R333: never a player unprovoked. A player on a floe is simply not seen as quarry.
            if(candidate instanceof Player&&!provokedBy.test(candidate)) continue;
            var under=candidate.blockPosition().below();
            var state=mob.level().getBlockState(under);
            if(!state.is(Blocks.ICE)&&!state.is(Blocks.PACKED_ICE)&&!state.is(Blocks.BLUE_ICE)
                    &&!state.is(Blocks.FROSTED_ICE)&&!state.is(Blocks.SNOW_BLOCK)) continue;
            floe=under;quarry=candidate;
            return true;
        }
        return false;
    }

    @Override public void tick() {
        // requiresUpdateEveryTick: on an odd tick the continue check is skipped, so a wash that ended on the tick before
        // (floe cleared) must not run once more and dereference the null floe.
        if(floe==null||phase==Phase.NONE) return;
        timer++;
        var at=Vec3.atCenterOf(floe);
        var toward=at.subtract(mob.position());
        double away=toward.horizontalDistance();
        // WHERE THIS ANIMAL STANDS IN THE LINE. Its own place in the pod's order, spread either side of the middle,
        // so four animals come in abreast rather than nose to tail.
        var others=pod.pod(LOOK);
        int index=Math.max(0,others.indexOf(mob));
        double station=(index-(others.size()-1)/2.0)*ABREAST;
        var offset=line.scale(station);

        switch(phase) {
            case LINE -> {
                var form=at.subtract(toward.normalize().scale(RUN_UP)).add(offset);
                mob.getMoveControl().setWantedPosition(form.x,at.y-1.2,form.z,speed*.8);
                mob.getLookControl().setLookAt(at.x,at.y,at.z);
                if(timer>LINE_TICKS||(away<RUN_UP+1.5&&timer>LINE_TICKS/2)) {phase=Phase.RUN;timer=0;}
            }
            case RUN -> {
                var aim=at.add(offset);
                mob.getMoveControl().setWantedPosition(aim.x,at.y-.6,aim.z,speed*1.9);
                mob.getLookControl().setLookAt(at.x,at.y,at.z);
                if(away<2.4||timer>RUN_TICKS) {phase=Phase.DIVE;timer=0;}
            }
            case DIVE -> {
                // DOWN AND UNDER, which is the part that actually makes the wave and is also the part that keeps a
                // six-metre animal from beaching itself on the ice it is attacking.
                var past=at.add(toward.normalize().scale(3)).add(offset);
                mob.getMoveControl().setWantedPosition(past.x,at.y-4,past.z,speed*1.7);
                if(timer>DIVE_TICKS) {phase=Phase.WASH;timer=0;wash(at);}
            }
            case WASH -> {
                if(timer>WASH_TICKS) {phase=Phase.NONE;floe=null;quarry=null;cool=COOLDOWN;}
            }
            default -> {}
        }
    }
    /** The wave. Everything standing on the floe goes into the water, away from the ice -- including anything the pod
     *  was not aiming at, because a wave does not choose. A player is exempt (see the class note). */
    private void wash(Vec3 at) {
        for(var entity:mob.level().getEntitiesOfClass(LivingEntity.class,
                net.minecraft.world.phys.AABB.ofSize(at,7,4,7),e->e.isAlive()&&!e.isInWater())) {
            if(entity instanceof Player&&!provokedBy.test(entity)) continue;
            var off=entity.position().subtract(mob.position()).normalize();
            entity.setDeltaMovement(off.x*WASH,.35,off.z*WASH);
        }
        mob.playSound(org.realisticworldgen.fabric.AtmosphereContent.voice("orca","blow"),2.2F,.9F);
    }
}
