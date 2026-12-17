package org.realisticworldgen.fabric.fauna;

import net.minecraft.util.RandomSource;

/** SMALL FAUNA 2.25 (SF2-31). The comb jelly's rules, pure: the band of water it keeps to (1+ below the surface and 1+ above the bed),
 *  where it drifts to, how a group stays within four blocks without piling on one spot, when a person or a fish disturbs it, how
 *  long the flash lasts, and the night glow and its running rainbow. {@link CombJelly} only carries them out, and the renderer reads
 *  the same numbers, so every rule here is a unit test that FAILS when the rule breaks. */
public final class CombJellyRules {
    private CombJellyRules() {}

    /** 2.1: the hitbox is .35 wide and .45 high. */
    public static final double HEIGHT=.6;
    /** DRIFT (2.25): a slow vertical and sideways drift at .02 blocks a tick. */
    public static final double DRIFT=.02;
    /** KEEPS OFF the surface and the bed: this many blocks of water between its top and the surface, and between its feet and the bed
     *  (a read of the column every {@link #BAND_EVERY} ticks). */
    public static final double SURFACE_GAP=1,BED_GAP=1;
    public static final int BAND_EVERY=20;
    /** The most of a water column the read looks at, blocks. */
    public static final int COLUMN_READ=40;
    /** GROUPS of 2-4 within this many blocks (UpsideDownJellyfish's cheap pattern): a straggler beyond it drifts back, the neighbour
     *  being looked for every {@link #COHESION_EVERY} ticks within {@link #NEIGHBOUR_SCAN} blocks. */
    public static final double GROUP_RADIUS=4,NEIGHBOUR_SCAN=12;
    public static final int COHESION_EVERY=40;
    /** The spot a straggler drifts to is on a ring round its neighbour of this radius range, so a group spreads and never stacks. */
    public static final double RING_MIN=1.5,RING_MAX=3.5;
    /** How far a drift's next spot is, sideways, and how far it is allowed to differ in height. */
    public static final double WANDER=3,WANDER_UP=1.5;
    /** DISTURB (2.25): a player or a fish within 2 blocks makes the body flash blue-green for {@link #FLASH_TICKS} ticks and throws
     *  {@link #SPARKS} {@code bioluminescent_spark} particles. It looks every {@link #DISTURB_EVERY} ticks and rests {@link #REST_TICKS}
     *  ticks after a flash, so one swimmer beside it does not make a strobe. */
    public static final double DISTURB_RANGE=2;
    public static final int FLASH_TICKS=20,SPARKS=6,DISTURB_EVERY=5,REST_TICKS=60;
    /** The comb beat: ticks one beat takes, least and most (each jelly has its own). */
    public static final int BEAT_MIN=36,BEAT_MAX=60;
    /** EIGHT comb rows, lit in a SIX-step rainbow (red, orange, yellow, green, blue, violet: one texel each, hard steps), shifting
     *  one texel every {@link #STEP_TICKS} ticks. */
    public static final int ROWS=8,STEPS=6,STEP_TICKS=3;
    /** The rainbow's colours (RGB), in order. */
    public static final int[] RAINBOW={0xE8402A,0xF0902A,0xF0D83A,0x4AC85A,0x3A8AE8,0x8A4AD8};
    /** The disturbed body's colour: blue-green. */
    public static final int FLASH_COLOUR=0x6EF0D0;
    /** The comb rows glow when the night is at least this dark (0..1). */
    public static final float GLOW_AT=.5F;

    // ---------------------------------------------------------------- the band it keeps to

    /** The range of FEET heights (least, then most) a jelly keeps to in a column whose water ends at {@code surfaceTop} and whose
     *  bed's top face is at {@code bedTop}: 1+ above the bed, and its top 1+ below the surface. A column too shallow for both gives
     *  the one height midway between (it never leaves a pool, and never rests on the bed or breaks the surface by choice). */
    public static double[] band(double surfaceTop,double bedTop) {
        double lo=bedTop+BED_GAP,hi=surfaceTop-SURFACE_GAP-HEIGHT;
        if(hi<lo) {double mid=(bedTop+surfaceTop-HEIGHT)/2;return new double[]{mid,mid};}
        return new double[]{lo,hi};
    }
    /** Whether feet height {@code y} is inside the band of that column (a tolerance of a few hundredths for the float of a position). */
    public static boolean inBand(double y,double surfaceTop,double bedTop) {
        var band=band(surfaceTop,bedTop);
        return y>=band[0]-.05&&y<=band[1]+.05;
    }
    /** The nearest height inside the band: where a jelly that has left it is sent. */
    public static double clampToBand(double y,double surfaceTop,double bedTop) {
        var band=band(surfaceTop,bedTop);
        return Math.max(band[0],Math.min(band[1],y));
    }
    /** The height a drift aims at: within {@link #WANDER_UP} of {@code y}, and a margin inside the band (so the drift of {@link #DRIFT}
     *  between two reads cannot carry it out) whenever the band is wide enough for one. */
    public static double pickHeight(double y,double surfaceTop,double bedTop,RandomSource random) {
        var band=band(surfaceTop,bedTop);
        double margin=Math.min(.3,(band[1]-band[0])/2);
        double lo=Math.max(band[0]+margin,y-WANDER_UP),hi=Math.min(band[1]-margin,y+WANDER_UP);
        if(hi<lo) return clampToBand(y,surfaceTop,bedTop);
        return lo+random.nextDouble()*(hi-lo);
    }
    /** Whether the jelly must be steered back: it is outside its band. */
    public static boolean needsCorrection(double y,double surfaceTop,double bedTop) {return !inBand(y,surfaceTop,bedTop);}

    // ---------------------------------------------------------------- the group

    /** Where a straggler drifts to so as to rejoin: a point on a ring of {@link #RING_MIN} to {@link #RING_MAX} blocks round its
     *  neighbour, at a random bearing, so every jelly of a group picks its OWN spot and none is sent to the same block. Null when it
     *  is already within {@link #GROUP_RADIUS} of the neighbour. */
    public static double[] cohesionTarget(double x,double z,double neighbourX,double neighbourZ,RandomSource random) {
        if(Math.hypot(x-neighbourX,z-neighbourZ)<=GROUP_RADIUS) return null;
        double angle=random.nextDouble()*Math.PI*2,radius=RING_MIN+random.nextDouble()*(RING_MAX-RING_MIN);
        return new double[]{neighbourX+Math.cos(angle)*radius,neighbourZ+Math.sin(angle)*radius};
    }

    // ---------------------------------------------------------------- the beat

    /** This jelly's beat, in ticks (36 to 60), from its individual number 0..1. */
    public static int beatTicks(float individual) {return BEAT_MIN+(int)(Math.max(0,Math.min(.999F,individual))*(BEAT_MAX-BEAT_MIN+1));}
    /** The comb beat's phase, 0..1, at {@code age} ticks (fractional): each jelly beats on its own clock. */
    public static float beat(float age,float individual) {
        float p=age/beatTicks(individual)+individual;
        return p-(float)Math.floor(p);
    }
    /** The share of its full push a jelly gives at a beat phase: it pulses, 0.2 at the weakest and 1.8 at the strongest, averaging 1,
     *  so the drift keeps {@link #DRIFT} on average. */
    public static double thrust(float beat) {return 1+.8*Math.sin(beat*Math.PI*2);}

    // ---------------------------------------------------------------- the disturbance

    /** Whether a thing at {@code distance} blocks disturbs a jelly: a player or a fish within {@link #DISTURB_RANGE}. */
    public static boolean disturbs(boolean playerOrFish,double distance) {return playerOrFish&&distance<=DISTURB_RANGE;}
    /** Whether a disturbance flashes it now: nothing is flashing and its rest has passed. */
    public static boolean mayFlash(int flashLeft,int restLeft) {return flashLeft<=0&&restLeft<=0;}
    /** The flash's strength 0..1 {@code age} ticks into it: full for the first half, then out, so it reads as a pulse of light. */
    public static float flash(float age) {
        if(age<0||age>=FLASH_TICKS) return 0F;
        return age<FLASH_TICKS/2F?1F:1F-(age-FLASH_TICKS/2F)/(FLASH_TICKS/2F);
    }

    // ---------------------------------------------------------------- the glow

    /** How dark the night is, 0..1, from the day clock (ticks): 0 by day, rising through dusk (12000 to 13500), 1 deep in the night,
     *  falling through the dawn (22500 to 24000). The surface light level is the same function of the clock, whatever the depth, so
     *  a jelly in deep water glows when a jelly in the shallows does. */
    public static float night(long clock) {
        long t=Math.floorMod(clock,24000L);
        if(t<12000) return 0F;
        if(t<13500) return (t-12000)/1500F;
        if(t<=22500) return 1F;
        return (24000-t)/1500F;
    }
    /** Whether the comb rows glow at that night strength. */
    public static boolean glows(float night) {return night>=GLOW_AT;}
    /** The rainbow phase (0..5) at a client tick: one texel's shift every {@link #STEP_TICKS} ticks. */
    public static int phase(long tick) {return (int)Math.floorMod(tick/STEP_TICKS,(long)STEPS);}
    /** The rainbow colour index (0..5) of the texel {@code texel} (counted up the row) at a rainbow phase: the colours run along the
     *  row, one step per texel, and move one texel per phase. */
    public static int colour(int texel,int phase) {return Math.floorMod(texel-phase,STEPS);}
}
