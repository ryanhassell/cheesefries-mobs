package org.realisticworldgen.fabric.fauna;

import net.minecraft.util.RandomSource;
import org.realisticworldgen.fabric.mob.BreachGoal;
import org.realisticworldgen.fabric.mob.LurkGoal;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.planet.Year;

/** MORE FAUNA MF-B17 (design/more-fauna/sturgeon.md 3 to 5). The sturgeon's rules as plain functions of numbers, so a test reads
 *  each one without an entity or a level: its size (an old one is a rare roll with a neighbourhood limit), when the spring run
 *  is open at the LOCAL phase, which way upstream is, when a step ends the push (a sturgeon never leaps), the run's stages and
 *  the roll at the surface, the deep cell a day hold takes, and the numbers of its breach.
 *
 *  <h2>The run, in one line</h2>
 *  Push upstream (minus the flow) at {@link #CRUISE}; a step ahead or the {@link #ARRIVE_PROGRESS} of the river ends the push;
 *  hold in the fast water for {@link #SPAWN_TICKS}, rolling every {@link #ROLL_EVERY_MIN} to {@link #ROLL_EVERY_MAX} ticks;
 *  drop downstream and never run again until {@link Year#spring} falls under {@link #RESET_SPRING}. */
public final class SturgeonRules {
    private SturgeonRules() {}

    // ---------------------------------------------------------------- size and hitbox

    /** .6 by .3 at scale 1 (the swimmer hitbox rule: about .4 of 1.5 m); the SCALE attribute grows it. */
    public static final float WIDTH=.6F,HEIGHT=.3F;
    /** How hard the river pushes it: a heavy fish, between the catfish's .05 and the open-water fish's .35. */
    public static final double COUPLING=.12D;
    /** A new sturgeon is this much of the model; an old one this much, 3 in 100 and never within 64 blocks of another. */
    public static final float NORMAL_MIN=.75F,NORMAL_MAX=1.15F,OLD_MIN=1.6F,OLD_MAX=2.0F,OLD_CHANCE=.03F;
    public static final double OLD_SPACING=64D;
    /** A sturgeon this big or bigger is old; a bucket holds only one under {@link #BUCKET_MAX_SCALE} (about a third of them). */
    public static final float OLD_SCALE=1.6F,BUCKET_MAX_SCALE=.9F;

    public static float rollScale(RandomSource random,boolean oldNear) {
        if(!oldNear&&random.nextFloat()<OLD_CHANCE) return OLD_MIN+random.nextFloat()*(OLD_MAX-OLD_MIN);
        return NORMAL_MIN+random.nextFloat()*(NORMAL_MAX-NORMAL_MIN);
    }
    public static boolean isOld(float scale) {return scale>=OLD_SCALE;}
    /** A sturgeon of this scale or more drops two raw sturgeon, not one; an old one drops 3 to 5 (its own table). */
    public static final float LARGE_SCALE=1F;
    /** Which loot table a sturgeon of {@code scale} drops from: the plain one (1 raw), the large one (2 raw, scale 1 or more) or the old
     *  one (3 to 5 raw). The path is under {@code loot_table/}. */
    public static String lootPath(float scale) {
        if(isOld(scale)) return "entities/sturgeon_old";
        return scale>=LARGE_SCALE?"entities/sturgeon_large":"entities/sturgeon";
    }
    /** A bucket takes a small sturgeon only: under scale .9. */
    public static boolean bucketable(float scale) {return scale<BUCKET_MAX_SCALE;}

    // ---------------------------------------------------------------- the stock's rules

    /** The warmest thermal a sturgeon column may have (no sturgeon in a tropical river). */
    public static final double WARMEST=.35;
    /** The river clause needs this much water, the lake clause this much (blocks). */
    public static final double RIVER_DEPTH=3,LAKE_DEPTH=4;
    /** The run column only counts where the river's progress is at most this (the lower and middle river). */
    public static final double RUN_PROGRESS_MAX=.6;
    /** The day hold looks for a hole this far (blocks) and within this many cells of its depth. */
    public static final int HOLE_REACH=12,HOLE_BAND=1;

    /** Whether a cell at {@code depth} counts as the deep hole's depth (within {@link #HOLE_BAND} of {@code hole}). */
    public static boolean deepCell(int depth,int hole) {return hole>0&&Math.abs(depth-hole)<=HOLE_BAND;}

    // ---------------------------------------------------------------- hours

    /** It forages at night (dusk to dawn, the stock's own clock) and holds in a deep hole by day. */
    public static boolean night(long clock) {return SmallFaunaStock.Rules.night(clock);}

    // ---------------------------------------------------------------- the spring run

    /** The run opens in the local spring at this weight of {@link Year#spring}, and a fish that has run can run again once it falls
     *  under {@link #RESET_SPRING}. */
    public static final float RUN_SPRING=.6F,RESET_SPRING=.2F;
    /** Blocks a tick at a cruise, a little under the salmon's .10; and the river's progress at which the push is over. */
    public static final double CRUISE=.07D,ARRIVE_PROGRESS=.6D;
    /** The hold lasts two game days; a roll every 100 to 300 ticks lasts 20 to 40 ticks and tips the back 35 to 60 degrees. */
    public static final int SPAWN_TICKS=48000,ROLL_EVERY_MIN=100,ROLL_EVERY_MAX=300,ROLL_MIN=20,ROLL_MAX=40;
    public static final float ROLL_DEGREES_MIN=35F,ROLL_DEGREES_MAX=60F;
    /** The model asks the river every 100 ticks whether the block is on a run reach (the salmon's recheck). */
    public static final int RECHECK=100;
    /** The largest vertical share of a tick's thrust: a push climbs the bed, it never leaps (the salmon's leap is .72). */
    public static final double MAX_CLIMB=.4D;
    /** The drop ends in water this deep (blocks). */
    public static final int DROP_DEPTH=3;

    /** The local spring: {@link Year#spring} of the LOCAL phase (the south half a year out). The global phase is never read. */
    public static boolean springOpen(float localPhase) {return Year.spring(localPhase)>=RUN_SPRING;}

    /** Whether a fish starts the run now: it has not run this spring, the local spring is open and the block is on a run reach. */
    public static boolean runOpen(float localPhase,boolean spawnedThisYear,boolean onRunReach) {
        return !spawnedThisYear&&onRunReach&&springOpen(localPhase);
    }
    /** The flag that says "ran this spring" clears once the local spring has gone ({@link Year#spring} under {@link #RESET_SPRING}). */
    public static boolean resetSpawned(float localPhase,boolean spawnedThisYear) {
        return spawnedThisYear&&!(Year.spring(localPhase)<RESET_SPRING);
    }

    /** The unit heading UPSTREAM from the water's velocity: minus the flow, flattened. Null when the stream is under .002 b/t. */
    public static double[] upstream(double flowX,double flowZ) {
        double speed=Math.hypot(flowX,flowZ);
        if(!(speed>.002)) return null;
        return new double[]{-flowX/speed,-flowZ/speed};
    }
    /** The unit heading DOWNSTREAM: the flow itself. Null when still. */
    public static double[] downstream(double flowX,double flowZ) {
        double speed=Math.hypot(flowX,flowZ);
        if(!(speed>.002)) return null;
        return new double[]{flowX/speed,flowZ/speed};
    }

    /** No cell is a step. */
    public static final int NONE=Integer.MIN_VALUE;
    /** Whether the way up is shut by a STEP: the water surface within 2 blocks upstream at least 1 higher than here, or a solid
     *  block there whose top is above the surface (a ledge). {@code surfaceAhead[i]} is the water surface y of the cell {@code i+1}
     *  blocks upstream ({@link #NONE} where there is no water), {@code solidTopAhead[i]} the top of a solid block there
     *  ({@link #NONE} where there is none). */
    public static boolean stepAhead(int surfaceHere,int[] surfaceAhead,int[] solidTopAhead) {
        for(int i=0;i<surfaceAhead.length&&i<2;i++) if(surfaceAhead[i]!=NONE&&surfaceAhead[i]>=surfaceHere+1) return true;
        for(int i=0;i<solidTopAhead.length&&i<2;i++) if(solidTopAhead[i]!=NONE&&solidTopAhead[i]>surfaceHere) return true;
        return false;
    }
    /** The vertical share of a push's thrust toward {@code dy} blocks of height to gain: eased, never over {@link #MAX_CLIMB}. */
    public static double climb(double dy) {return Math.max(-MAX_CLIMB,Math.min(MAX_CLIMB,dy*.5));}

    /** The run's stages. */
    public enum Stage {IDLE,PUSH,HOLD,DROP}

    /** One fish's run as a small machine, pure: the goal feeds it the world's answers and obeys its stage. */
    public static final class Run {
        private Stage stage=Stage.IDLE;
        private boolean spawned;
        private int timer,rollIn,rolling,rollLength;

        public Stage stage() {return stage;}
        public boolean spawnedThisYear() {return spawned;}
        public void spawnedThisYear(boolean spawned) {this.spawned=spawned;}
        public int holdLeft() {return timer;}
        public boolean rolling() {return rolling>0;}

        /** The season tick: clears the flag after the spring. Never touches a running fish's stage. */
        public void season(float localPhase) {spawned=resetSpawned(localPhase,spawned);}
        /** IDLE to PUSH when the run is open. Returns whether it began. */
        public boolean begin(float localPhase,boolean onRunReach) {
            if(stage!=Stage.IDLE||!runOpen(localPhase,spawned,onRunReach)) return false;
            stage=Stage.PUSH;
            return true;
        }
        /** The push ends: a step ahead, or the river's progress at {@link #ARRIVE_PROGRESS} or more. It is NEVER a leap. */
        public boolean arriveCheck(boolean stepAhead,double progress) {
            if(stage!=Stage.PUSH||!(stepAhead||progress>=ARRIVE_PROGRESS)) return false;
            stage=Stage.HOLD;
            timer=SPAWN_TICKS;
            return true;
        }
        /** One tick of the hold; at the end the fish has spawned (the flag is set NOW, not on arrival) and drops. */
        public void tickHold(RandomSource random) {
            if(stage!=Stage.HOLD) return;
            if(rolling>0) rolling--;
            else if(--rollIn<=0) {
                rollLength=ROLL_MIN+random.nextInt(ROLL_MAX-ROLL_MIN+1);
                rolling=rollLength;
                rollIn=ROLL_EVERY_MIN+random.nextInt(ROLL_EVERY_MAX-ROLL_EVERY_MIN+1);
            }
            if(--timer<=0) {spawned=true;stage=Stage.DROP;rolling=0;}
        }
        /** How far into this roll it is, 0..1 (0 when not rolling). */
        public float rollShare() {return rolling>0&&rollLength>0?1F-rolling/(float)rollLength:0F;}
        /** Another fish rolled within 4 blocks: a fish that is holding and not rolling rolls on its next tick. */
        public void nudgeRoll() {if(stage==Stage.HOLD&&rolling==0) rollIn=0;}
        /** The drop reached deep water: the run is over. */
        public void dropped() {if(stage==Stage.DROP) stage=Stage.IDLE;}
        /** Anything that ends the run early (the fish left the water, was bucketed, or fled far): back to IDLE, the flag untouched. */
        public void abort() {stage=Stage.IDLE;rolling=0;}
    }

    /** The tilt of the back at {@code share} (0..1) of a roll of {@code degrees}: a half sine, so it tips and comes back. */
    public static float rollAngle(float share,float degrees) {return (float)(Math.sin(Math.PI*Math.max(0F,Math.min(1F,share)))*degrees);}

    // ---------------------------------------------------------------- the breach

    /** The sturgeon's breach: {@link BreachGoal.Breach#side()} with its own countdown (600 to 1800 ticks, a minute a fish), water 3
     *  deep (not 4), an apex of 1.5 and a splash at .3. */
    public static BreachGoal.Breach breach() {
        return new BreachGoal.Breach(600,1800,600,3,6,32,3,1,4,4,1.5,.12,BreachGoal.Landing.SIDE,.9F,.3F,3,10,20);
    }
    /** In the spring hold the countdown halves. */
    public static BreachGoal.Breach breachInRun() {return breach().withCountdown(300,900);}

    // ---------------------------------------------------------------- the hold spec (LurkGoal)

    /** The day hold: kind HOLD at its own capacity 2, 8 blocks wide and 2 deep, 400 to 1200 ticks a hold, swimming at .2. */
    public static LurkGoal.Spec dayHold() {
        return new LurkGoal.Spec(LooseSpots.HOLD,LooseSpots.HOLD_CAPACITY,8,2,400,1200,6,40,.2);
    }
    /** The run's gathering in the fast water: kind STEP at its own capacity 3, within 6 of the arrival point. */
    public static LurkGoal.Spec stepHold() {
        return new LurkGoal.Spec(LooseSpots.STEP,LooseSpots.STEP_CAPACITY,6,2,SPAWN_TICKS,SPAWN_TICKS,4,40,.15);
    }

    // ---------------------------------------------------------------- feeding

    /** Ticks after a meal that it does not strike again: 600 to 1200 (the strike cooldown). */
    public static final int FEED_MIN=600,FEED_MAX=1200;
    /** Its strike reach (blocks) along the bed. */
    public static final double SNAP_REACH=1.3D;
}
