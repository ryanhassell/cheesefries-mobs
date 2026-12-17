package org.realisticworldgen.fabric.mob;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** R331, R366. THE RUT: two males back off from each other, rear, and come together head to head, over and over,
 *  with a crack that carries.
 *
 *  A shoving contest over an OBJECT -- a ball, a shell, a fish -- is the other half of this pair, and they are NOT the same
 *  behaviour. In a contest one animal has the object, the other wants it, and it
 *  ends when somebody has it. A clash is about RANK: there is nothing to win but the argument, neither animal is
 *  carrying anything, and what a player watches is the rhythm of it -- apart, rear, charge, CRACK, apart again --
 *  rather than a tug of war. A contest is a shoving match held at arm's length; a clash is a series of discrete
 *  collisions with a beat, and the beat is the animal.
 *
 *  <h2>The cycle</h2>
 *  {@link #APART} blocks of backing off, a rear held at the top, a short charge, and the crack on contact; then the
 *  same again from wherever the two ended up. It runs for {@link #ROUNDS} rounds or until one of them has had
 *  enough, which is decided by the same weighted luck a contest uses, so the bigger animal usually wins and does not
 *  always.
 *
 *  NOTHING IS HURT. R331 does not ask for damage and an animal that could kill its rival in the rut would empty a
 *  crag of its own kind over a season. The clash costs a little stamina and a lot of noise.
 *
 *  <h2>The sound is the point</h2>
 *  R331 names it: "clash horns with a crack that carries". So the crack is played at a range several times a normal
 *  mob sound's, on the tick the two actually meet rather than on a timer, and it is the one thing about this goal
 *  that reaches a player who is not watching.
 *
 *  <h2>Cheap</h2>
 *  One box query every {@link MobBehaviour#SEARCH_EVERY} ticks, and only in season and only for an adult male: the
 *  caller answers both, because a season is the caller's own (R336's {@link org.realisticworldgen.fabric.bird.BirdSeason}
 *  for a bird, a simple window for anything else) and sex is the animal's. */
public class ClashGoal extends Goal {
    /** How far the pair back off between rounds, how close they have to come for the horns to meet, and how far
     *  apart one may be before the whole thing is off. */
    public static final double APART=5.5,MEET=2.1,LOSE=14;
    /** The rounds a clash runs to, the ticks of backing off, of rearing, and of the charge itself. The rear is HELD
     *  -- it is the part a player recognises -- and the charge is the fastest thing either animal does. */
    public static final int ROUNDS=6,BACK=26,REAR=14,CHARGE=16;
    /** How hard the crack throws the pair back off each other. */
    public static final double RECOIL=.34;

    /** Where in one round the pair are. A clash is a rhythm, so it is a state machine and not a timer. */
    public enum Beat {BACKING,REARING,CHARGING,STRUCK}

    private final PathfinderMob mob;
    private final double speed;
    private final java.util.function.BooleanSupplier inSeason;
    private final java.util.function.ToDoubleFunction<LivingEntity> strength;
    private final java.util.function.Consumer<Beat> showing;
    private final SoundEvent crack;

    private LivingEntity rival;
    private Beat beat=Beat.BACKING;
    private int timer,round,search;
    private double mine,theirs;

    /** @param inSeason whether this animal is in the rut at all: the cheap gate asked before anything else.
     *  @param showing  told what the pair are doing this instant, so the model has the four poses R334 asks for. */
    public ClashGoal(PathfinderMob mob,double speed,java.util.function.BooleanSupplier inSeason,
            java.util.function.ToDoubleFunction<LivingEntity> strength,
            java.util.function.Consumer<Beat> showing,SoundEvent crack) {
        this.mob=mob;this.speed=speed;this.inSeason=inSeason;this.strength=strength;
        this.showing=showing;this.crack=crack;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
    }

    @Override public boolean canUse() {
        if(mob.level().isClientSide()||mob.isBaby()||mob.getTarget()!=null) return false;
        if(!inSeason.getAsBoolean()) return false;
        if(--search>0) return false;
        search=MobBehaviour.SEARCH_EVERY;
        var found=MobBehaviour.nearest(mob,APART*2,e->e instanceof LivingEntity other&&!other.isBaby()
                &&MobBehaviour.sameKind(mob,other)&&other instanceof PathfinderMob);
        if(!(found instanceof LivingEntity living)) return false;
        // Only ONE of the pair runs the clash, or both of them drive the other's recoil twice over and the rhythm
        // doubles. The one with the lower UUID leads; the other's own copy of this goal sees a rival that is
        // already clashing and stands down, which is the cheapest tie-break there is and is stable.
        if(living instanceof ClashPartner partner&&partner.clashing()) return false;
        if(mob.getUUID().compareTo(living.getUUID())>0) return false;
        rival=living;
        return true;
    }
    @Override public boolean canContinueToUse() {
        return rival!=null&&rival.isAlive()&&round<ROUNDS&&mine>0&&theirs>0
                &&mob.distanceToSqr(rival)<LOSE*LOSE&&inSeason.getAsBoolean();
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}

    @Override public void start() {
        round=0;timer=BACK;beat=Beat.BACKING;
        mine=strength.applyAsDouble(mob);
        theirs=strength.applyAsDouble(rival);
        showing.accept(Beat.BACKING);
    }
    @Override public void stop() {
        rival=null;round=0;timer=0;mine=0;theirs=0;beat=Beat.BACKING;
        showing.accept(null);
        mob.getNavigation().stop();
    }

    @Override public void tick() {
        if(rival==null) return;
        MobBehaviour.face(mob,rival);
        if(rival instanceof PathfinderMob other) MobBehaviour.face(other,mob);
        if(--timer>0&&beat!=Beat.CHARGING) {run();return;}
        switch(beat) {
            case BACKING->{
                // Far enough apart to get up speed? If not, keep backing.
                if(mob.distanceTo(rival)<APART) {timer=BACK/2;run();return;}
                beat=Beat.REARING;timer=REAR;mob.getNavigation().stop();
            }
            case REARING->{beat=Beat.CHARGING;timer=CHARGE;}
            case CHARGING->{
                if(mob.distanceTo(rival)<=MEET) {strike();return;}
                if(timer<=0) {beat=Beat.BACKING;timer=BACK;round++;}
            }
            case STRUCK->{beat=Beat.BACKING;timer=BACK;}
        }
        showing.accept(beat);
        run();
    }

    /** What the animal does during the beat it is in. Backing is a walk AWAY, which no vanilla goal does for a
     *  reason a mob chose itself, so it is driven as a move target behind the animal. */
    private void run() {
        switch(beat) {
            case BACKING->{
                if(!mob.getNavigation().isDone()) return;
                var away=mob.position().add(mob.position().subtract(rival.position()).normalize().scale(APART));
                mob.getNavigation().moveTo(away.x,away.y,away.z,speed*.8);
            }
            case REARING->mob.getNavigation().stop();
            case CHARGING->{
                // A charge is not a path: it is a straight run at the other animal, which is why it is velocity and
                // not navigation. A pathfinder asked to walk at something two blocks away spends the whole charge
                // deciding, and the beat is lost.
                var at=rival.position().subtract(mob.position());
                var push=new Vec3(at.x,0,at.z).normalize().scale(.12);
                mob.setDeltaMovement(mob.getDeltaMovement().add(push.x,0,push.z));
                if(mob.distanceTo(rival)<=MEET) strike();
            }
            case STRUCK->mob.getNavigation().stop();
        }
    }

    /** The moment the horns meet: the crack, the recoil, and one round of the argument spent. */
    private void strike() {
        beat=Beat.STRUCK;timer=BACK/2;round++;
        showing.accept(Beat.STRUCK);
        var apart=mob.position().subtract(rival.position());
        var push=new Vec3(apart.x,0,apart.z).normalize().scale(RECOIL);
        mob.setDeltaMovement(mob.getDeltaMovement().add(push.x,.12,push.z));
        rival.setDeltaMovement(rival.getDeltaMovement().add(-push.x,.12,-push.z));
        if(crack!=null)
            // R331: "a crack that carries". Loud, and deliberately louder than a mob sound usually is, because
            // carrying across a valley is the behaviour a player standing at the bottom of one actually meets.
            mob.level().playSound(null,mob.getX(),mob.getY(),mob.getZ(),crack,SoundSource.NEUTRAL,
                    2.6F,.92F+mob.getRandom().nextFloat()*.16F);
        double luck=.6+mob.getRandom().nextDouble()*.8;
        theirs-=mine*luck*.18;
        mine-=theirs*(1.6-luck)*.18;
    }

    /** Whether this animal is in a clash right now, and which beat of it -- read by the model, and by the other
     *  animal's own copy of this goal so that only one of the pair drives the rhythm. */
    public boolean clashing() {return rival!=null;}
    public Beat beat() {return rival==null?null:beat;}

    /** What an animal publishes so its rival's goal can see it is already busy. One method, because reading another
     *  mob's goal list is protected and would be a mixin's work for a question one field answers. */
    public interface ClashPartner {
        boolean clashing();
    }
}
