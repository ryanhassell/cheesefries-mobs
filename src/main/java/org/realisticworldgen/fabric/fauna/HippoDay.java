package org.realisticworldgen.fabric.fauna;

import net.minecraft.util.RandomSource;

import java.util.UUID;

/** BIG FAUNA BF-B7 (1.8). THE HIPPO'S DAY, pure: when it is in its pool and when it is out grazing, how far it strays, and the long
 *  rhythm of coming up for air. Nothing here knows Minecraft but the random source and the UUID, so each rule is tested on numbers.
 *
 *  <ul>
 *  <li><b>Water by day, land by night.</b> {@link #ashore}: out from {@link #OUT_FROM} to {@link #BACK_BY} on the day clock, each
 *      animal's edges moved by its own {@link #jitter} so a pod leaves and returns over a few minutes, not on one tick.</li>
 *  <li><b>Within {@link #RANGE} of its pool</b> at night ({@link #inRange}).</li>
 *  <li><b>Air.</b> A hippo comes up every 3 to 5 minutes ({@link #BUDGET_MIN} to {@link #BUDGET_MAX}); its tank
 *      ({@link #MAX_AIR}) is sized so the mind's drowning line ({@link #DROWN_AT} of the tank) is later than the longest dive, and it
 *      fills fast at the surface ({@link #REFILL} a tick), so the rhythm is the budget's and not the tank's.</li>
 *  </ul> */
public final class HippoDay {
    private HippoDay() {}

    /** The day clock (0 to 24000): out of the water from here ... */
    public static final long OUT_FROM=13000;
    /** ... until here, when it is back in. */
    public static final long BACK_BY=23000;
    /** The most an animal's own edge moves, ticks. */
    public static final int JITTER=800;
    /** How far from its pool it grazes at night, blocks. */
    public static final int RANGE=32;

    /** One dive's budget, ticks: 3 to 5 minutes. */
    public static final int BUDGET_MIN=3600,BUDGET_MAX=6000;
    /** The tank, ticks of air: a vanilla mob has 300. */
    public static final int MAX_AIR=16000;
    /** The share of the tank under which the mind calls an animal under water drowning ({@code Mind.drowning}). */
    public static final float DROWN_AT=.6F;
    /** Air regained a tick with the head out of the water. */
    public static final int REFILL=80;

    /** The day clock of a level's time. */
    public static long dayTime(long clock) {return Math.floorMod(clock,24000L);}

    /** Whether an animal with this jitter is out of the water at this day-clock time. */
    public static boolean ashore(long dayTime,int jitter) {
        long t=dayTime(dayTime);
        return t>=OUT_FROM+jitter&&t<BACK_BY-jitter;
    }
    /** Whether it belongs in the water (the other half of {@link #ashore}). */
    public static boolean inPool(long dayTime,int jitter) {return !ashore(dayTime,jitter);}
    /** An animal's own edge, 0 to {@link #JITTER}-1, from its UUID. */
    public static int jitter(UUID id) {return (int)((id.getLeastSignificantBits()>>>3)&0x7FFFFFFL)%JITTER;}

    /** Whether a spot is within grazing range of the pool anchor. */
    public static boolean inRange(double dx,double dz) {return dx*dx+dz*dz<=(double)RANGE*RANGE;}

    /** One dive's budget. */
    public static int budget(RandomSource random) {return BUDGET_MIN+random.nextInt(BUDGET_MAX-BUDGET_MIN+1);}
    /** The longest a dive can run before the mind's drowning line, ticks (air falls one a tick). */
    public static int drownAfter() {return (int)(MAX_AIR*(1F-DROWN_AT));}
    /** The air after a tick with the head out of the water. */
    public static int refill(int air) {return Math.min(MAX_AIR,air+REFILL);}
}
