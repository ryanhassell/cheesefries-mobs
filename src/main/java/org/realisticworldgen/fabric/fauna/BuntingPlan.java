package org.realisticworldgen.fabric.fauna;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** SMALL FAUNA 2 (SF2-21, design 2.15, BIRDS-NESTS A4, A5, A7). The snow bunting flock's numbers and its small pure rules, so a test
 *  asks the rule and not the entity: which plumage, how many birds, when the patch rolls and where, how far the next patch is, and how
 *  far the nests may be. Nothing here reads a level. */
public final class BuntingPlan {
    private BuntingPlan() {}

    /** The plumage byte of the render contract: winter (a pale brown wash over the back, rusty head) or breeding (a white bird with a
     *  black back). It follows {@code BirdSeason.nesting}: the breeding season is when the males are white. */
    public enum Plumage {
        WINTER,BREEDING;
        public static Plumage of(boolean breeding) {return breeding?BREEDING:WINTER;}
        public static Plumage from(int ordinal) {return values()[Mth.clamp(ordinal,0,values().length-1)];}
    }

    /** 2.15: a breeding flock is 6 to 10 birds, a winter flock 10 to 20. */
    public static final int BREEDING_MIN=6,BREEDING_MAX=10,WINTER_MIN=10,WINTER_MAX=20;
    /** The patch rolls forward every 200 to 600 ticks, by 2 to 4 blocks, at this speed (blocks a tick: a shuffle, not a flight). */
    public static final int ROLL_MIN=200,ROLL_MAX=600;
    public static final double ROLL_BY_MIN=2,ROLL_BY_MAX=4,ROLL_SPEED=.09;
    /** The roll turns up to this many radians off the last heading, and is tried this many times a turn before it is given up. */
    public static final double ROLL_TURN=.9;
    public static final int ROLL_TRIES=4;
    /** 2.15: with no player near, a feeding flock rises at random one tick in this many (a wheel of its own). */
    public static final int WHEEL_ODDS=2000;
    /** After a wheel the next patch is 10 to 20 blocks from where the wheel ended, and never more than {@link #TETHER} from the flock's area. */
    public static final double NEXT_MIN=10,NEXT_MAX=20,TETHER=40;
    public static final int NEXT_TRIES=14;
    /** A patch with an ice worm under it scores this much over a bare one. */
    public static final double WORM_BONUS=2.0;
    /** The season is read (and the plumage kept to it) this often, in ticks. */
    public static final int SEASON_EVERY=1200;
    /** A glide that has not arrived after this many ticks is given up. */
    public static final int GLIDE_LIMIT=140;

    /** A5: the breeding flock keeps up to three crevice nests, within 16 of its feeding patch, two apart; it works at them every 100 ticks;
     *  a nest the flock has left more than {@link #FAR} behind is let go. */
    public static final int NESTS_MOST=3,NEST_REACH=16,NEST_APART=2,EVERY=100,SITE_TRIES=2;
    public static final double FAR=80;
    /** A hatch fledges into a flock this close (blocks); farther, the nestlings found a new flock at the nest. */
    public static final double FLEDGE_REACH=64;
    /** A trill every 60 to 120 ticks in flight when a player is within 40. */
    public static final int TRILL_MIN=60,TRILL_MAX=120;
    public static final double TRILL_HEARD=40;

    /** How many birds a new flock is: 6 to 10 in the breeding season, 10 to 20 out of it. Always inside the flock's 6 to 40. */
    public static int rollCount(RandomSource random,boolean breeding) {
        return BirdFlock.rollCount(random,breeding?BREEDING_MIN:WINTER_MIN,breeding?BREEDING_MAX:WINTER_MAX);
    }
    /** Ticks until the next roll. */
    public static int rollDelay(RandomSource random) {return ROLL_MIN+random.nextInt(ROLL_MAX-ROLL_MIN+1);}
    /** How far a roll goes, in blocks. */
    public static double rollBy(RandomSource random) {return ROLL_BY_MIN+random.nextDouble()*(ROLL_BY_MAX-ROLL_BY_MIN);}
    /** The heading of the next try: the last one turned a little, and each further try turned more, alternating sides. */
    public static double rollHeading(double last,int attempt,RandomSource random) {
        double turn=(random.nextDouble()-.5)*ROLL_TURN;
        if(attempt>0) turn+=(attempt%2==0?1:-1)*(Math.PI/3)*((attempt+1)/2);
        return last+turn;
    }
    /** The point a roll of {@code by} blocks along {@code heading} (radians, x toward z) reaches from {@code from}. */
    public static Vec3 rollTarget(Vec3 from,double heading,double by) {
        return new Vec3(from.x+Math.cos(heading)*by,from.y,from.z+Math.sin(heading)*by);
    }
    /** One glide step toward {@code to}: at most {@code speed} along the way, never past it. */
    public static Vec3 glideStep(Vec3 at,Vec3 to,double speed) {
        double dx=to.x-at.x,dz=to.z-at.z,d=Math.hypot(dx,dz);
        if(d<=speed) return new Vec3(dx,0,dz);
        return new Vec3(dx/d*speed,0,dz/d*speed);
    }
    /** Whether a glide has arrived. */
    public static boolean arrived(Vec3 at,Vec3 to) {return Math.hypot(to.x-at.x,to.z-at.z)<.15;}
    /** Whether a roll may stand on a column whose top is {@code columnY} when the flock's feet are at {@code feetY}: level with it or down
     *  to three blocks (the flock walks down a step, never up one). */
    public static boolean rollable(double feetY,int columnY) {return columnY<=feetY+.25&&columnY>=feetY-3;}
    /** Whether a point stays inside the flock's tether round its area. */
    public static boolean tethered(Vec3 area,double x,double z) {return Math.hypot(x-area.x,z-area.z)<=TETHER;}
    /** The wheel, at random: one tick in {@link #WHEEL_ODDS}. Pure over the roll. */
    public static boolean wheelsNow(RandomSource random) {return random.nextInt(WHEEL_ODDS)==0;}
}
