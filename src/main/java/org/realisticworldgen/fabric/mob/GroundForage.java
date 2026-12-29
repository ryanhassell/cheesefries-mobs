package org.realisticworldgen.fabric.mob;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;
import org.realisticworldgen.fabric.fauna.FoodWeb;
import org.realisticworldgen.fabric.fauna.SwarmEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.ToDoubleFunction;

/** SMALL FAUNA 2.0.3 (SF-2b). GROUND FORAGE: what a duck does about a {@link MobBehaviour.Prey} lying about on
 *  the land -- an earthworm, a lizard's dropped tail -- or, for a dabbling duck, floating at hand.
 *
 *  It is one small per-bird state machine and a bounded scan, and nothing else. The PREY decides whether it can be taken
 *  ({@link MobBehaviour.Prey#takeableBy}) after the bird excludes kept animals. A bird:
 *  <ol>
 *  <li>looks every {@link #LOOK_EVERY} ticks, in one box of {@link #SPOT} blocks, and never while a player is within
 *      {@link #SHY} or while it is resting from its last meal;</li>
 *  <li>goes to the nearest prey it has not just been refused by (flying if it is far, walking if it is near);</li>
 *  <li>stands within {@link #TAKE_REACH}, pecks {@code pecks} times ({@link #PECK_TICKS} each), asks the prey ONE more time,
 *      and takes it;</li>
 *  <li>then rests {@link #COOLDOWN} ticks: so sixteen worms are a morning's work, not a second's.</li>
 *  </ol>
 *  Cheap by construction: one box query per look, no radius search, no per-tick scan, one remembered refusal. */
public final class GroundForage<P> {
    /** A prey's own consent can still discard a kept individual. Keep the usual partial
     *  meals from unnamed swarms, but protect named animals even on the last bite. */
    public static boolean wild(Entity prey) {
        if(prey instanceof LivingEntity living&&!WildPrey.ok(living)) return false;
        return prey instanceof SwarmEntity||!FoodWeb.kept(prey);
    }

    /** Ticks between looks. */
    public static final int LOOK_EVERY=40;
    /** How far a bird sees prey on the land, and how far up and down. */
    public static final double SPOT=16,SPOT_UP=4;
    /** A player closer than this and the bird does not forage (it is wary of people), or stops. */
    public static final double SHY=6;
    /** Within this the prey can be taken: the same 1.2 the prey's own {@link MobBehaviour.Prey#takeableBy} is written for. */
    public static final double TAKE_REACH=1.2;
    /** Ticks a bird rests after a meal: at most one prey per this. */
    public static final int COOLDOWN=200;
    /** Ticks it rests after a failed or interrupted try, and how long a prey that refused it is left alone. */
    public static final int ABANDON_REST=80,REFUSED_FOR=1200;
    /** Ticks it gives a trip before it abandons it, and ticks in one peck. */
    public static final int GIVE_UP=360,PECK_TICKS=14;
    /** Pecks before it takes: a duck's dabble twice. (BN-3 removed the corvid's three; a new forager passes its own count.) */
    public static final int DUCK_PECKS=2;
    /** A duck on land forages only this near its water, and from the water takes only within {@link #TAKE_REACH}. */
    public static final double DUCK_WATER=6;

    /** What the bird does this tick. */
    public enum Act {NONE,WALK,PECK,TAKE,ABORT}

    private final int pecks;
    private P target,refused;
    private int trip,peckTime;
    private long freeAt,refusedUntil;
    private int doneAll;

    public GroundForage(int pecks) {this.pecks=pecks;}

    /** The prey it is on its way to or pecking at, or null. */
    public P target() {return target;}
    public boolean busy() {return target!=null;}
    /** How many it has taken so far. */
    public int taken() {return doneAll;}
    /** The step of the peck it is in, 0 to 1, for the animation. */
    public float peckPhase() {return Math.min(.999F,(peckTime%PECK_TICKS)/(float)PECK_TICKS);}
    /** Whether it may look for prey now: not busy, rested, and nobody is near. */
    public boolean mayLook(long now,boolean playerNear) {
        if(refused!=null&&now>=refusedUntil) refused=null;
        return target==null&&now>=freeAt&&!playerNear;
    }
    /** Whether this prey refused it a moment ago (so it is not walked to again at once). */
    public boolean refusedLately(P prey,long now) {return prey==refused&&now<refusedUntil;}

    /** The nearest of the found whose squared distance is within {@link #SPOT}, skipping a prey that refused it; null if none. */
    public P nearest(List<? extends P> found,ToDoubleFunction<P> distSq,long now) {
        P best=null;double least=SPOT*SPOT;
        for(P prey:found) {
            if(prey==null||refusedLately(prey,now)) continue;
            double d=distSq.applyAsDouble(prey);
            if(d<=least) {least=d;best=prey;}
        }
        return best;
    }
    /** BIRDS-NESTS 2.7 (BN-6). LOOSE: of the prey in sight (within {@link #SPOT}, none that refused it lately and, when given, only
     *  those {@code free} accepts, a prey nobody else has claimed), one by softmax over the distance. The nearest-only search
     *  sent every bird that looked in the same tick to the same worm. Null if none. */
    public P nearest(List<? extends P> found,ToDoubleFunction<P> distSq,long now,net.minecraft.util.RandomSource random,
                     java.util.function.Predicate<P> free) {
        return LooseSpots.prey(random,found,distSq,SPOT,p->!refusedLately(p,now)&&(free==null||free.test(p)));
    }
    /** Sets out for a prey. */
    public void begin(P prey) {target=prey;trip=0;peckTime=0;}
    /** Leaves a prey alone for {@link #REFUSED_FOR} ticks without setting out for it (it is out of the bird's bounds). */
    public void refuse(P prey,long now) {
        refused=prey;refusedUntil=now+REFUSED_FOR;
        freeAt=Math.max(freeAt,now+ABANDON_REST);
    }
    /** Drops the trip and rests a little. */
    public void abandon(long now,boolean refusedByPrey) {
        if(refusedByPrey) {refused=target;refusedUntil=now+REFUSED_FOR;}
        target=null;peckTime=0;trip=0;
        freeAt=Math.max(freeAt,now+ABANDON_REST);
    }
    /** One tick of a trip.
     *  @param distSq squared distance from the bird to the prey.
     *  @param playerNear whether a player is within {@link #SHY}.
     *  @param takeable the prey's own answer, asked only when the bird is within reach.
     *  @return what the bird does: WALK (still going), PECK (at it and pecking), TAKE (it has pecked enough and the prey
     *  agrees: the caller calls {@code taken}), ABORT (given up), NONE (not on a trip). */
    public Act tick(long now,double distSq,boolean playerNear,BooleanSupplier takeable) {
        if(target==null) return Act.NONE;
        if(playerNear) {abandon(now,false);return Act.ABORT;}
        if(++trip>GIVE_UP) {abandon(now,false);return Act.ABORT;}
        if(distSq>TAKE_REACH*TAKE_REACH) {peckTime=0;return Act.WALK;}
        if(!takeable.getAsBoolean()) {abandon(now,true);return Act.ABORT;}
        peckTime++;
        if(peckTime<pecks*PECK_TICKS) return Act.PECK;
        // The last peck is done and the prey still agrees (asked just above): it is taken.
        target=null;peckTime=0;trip=0;doneAll++;
        freeAt=now+COOLDOWN;
        return Act.TAKE;
    }

    /** Every {@link MobBehaviour.Prey} in one box round a bird: {@link #SPOT} out and {@link #SPOT_UP} up and down. The ONLY
     *  world query this class makes; the birds call it at most once every {@link #LOOK_EVERY} ticks. Prey that is
     *  afloat or swimming is left out (a land forage; a dabbling duck asks {@link #nearAtHand}), as is the bird itself. */
    public static List<Entity> onLand(Level level,PathfinderMob bird) {
        var found=new ArrayList<Entity>();
        for(Entity entity:level.getEntities(bird,bird.getBoundingBox().inflate(SPOT,SPOT_UP,SPOT),
                e->e instanceof MobBehaviour.Prey&&e.isAlive()&&!e.isInWater()&&!e.isPassenger())) found.add(entity);
        return found;
    }
    /** Every {@link MobBehaviour.Prey} within {@link #TAKE_REACH} (and a little more) of a bird, afloat or not: a dabbling
     *  duck's search. */
    public static List<Entity> nearAtHand(Level level,PathfinderMob bird) {
        var found=new ArrayList<Entity>();
        for(Entity entity:level.getEntities(bird,bird.getBoundingBox().inflate(TAKE_REACH+.4),
                e->e instanceof MobBehaviour.Prey&&e.isAlive()&&!e.isPassenger())) found.add(entity);
        return found;
    }
}
