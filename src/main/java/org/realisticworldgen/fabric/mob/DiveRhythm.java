package org.realisticworldgen.fabric.mob;

import net.minecraft.util.RandomSource;

/** OTTER-SWIM 2.2. THE DIVE CLOCK, pure: how long a diver stays down, when it must come up, how long it breathes.
 *
 *  A diver (the river otter) rolls ONE budget when its eyes go under: 30 to 60 seconds. While it is hunting the budget may
 *  run on to 90. Whatever the budget, it comes up at once when its air is under half the tank, and at the top it breathes
 *  for 2.5 to 5 seconds, and at least until the tank is full. Nothing here knows about Minecraft but the random source,
 *  so the rhythm is tested without a world. */
public final class DiveRhythm {
    private DiveRhythm() {}

    /** The dive budget, ticks: 30 to 60 seconds, uniform. */
    public static final int BUDGET_MIN=600,BUDGET_MAX=1200;
    /** The longest a hunting dive may be stretched to, ticks (90 seconds). */
    public static final int HUNT_CAP=1800;
    /** How much a hunt adds to the budget before the cap. */
    public static final int HUNT_EXTRA=600;
    /** The hard floor: up at once when the air is under this share of the tank. */
    public static final float AIR_FLOOR=.5F;
    /** A breath at the surface, ticks: 2.5 to 5 seconds. */
    public static final int BREATH_MIN=50,BREATH_MAX=100;
    /** The longest a breath may be held for the tank to fill before the diver goes down anyway, ticks. */
    public static final int BREATH_GRACE=200;

    /** One dive's budget, rolled when the eyes go under. */
    public static int budget(RandomSource random) {return BUDGET_MIN+random.nextInt(BUDGET_MAX-BUDGET_MIN+1);}
    /** The budget while hunting: stretched by {@link #HUNT_EXTRA} but never past {@link #HUNT_CAP}; not hunting, as rolled. */
    public static int extend(int budget,boolean hunting) {return hunting?Math.max(budget,Math.min(HUNT_CAP,budget+HUNT_EXTRA)):budget;}
    /** Whether it has to come up now: out of its budget, or the air is under half the tank. */
    public static boolean mustRise(int under,int budget,int air,int max) {return under>=budget||air<max*AIR_FLOOR;}
    /** How long this breath lasts at least, ticks. */
    public static int breath(RandomSource random) {return BREATH_MIN+random.nextInt(BREATH_MAX-BREATH_MIN+1);}
    /** Whether the breath is over: its time is up and the tank is full -- or the grace has run out (a roofed pool that
     *  cannot fill). */
    public static boolean breathDone(int atSurface,int breath,int air,int max) {
        return atSurface>=breath&&(air>=max||atSurface>=breath+BREATH_GRACE);
    }
}
