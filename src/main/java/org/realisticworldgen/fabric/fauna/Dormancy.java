package org.realisticworldgen.fabric.fauna;

/**
 * SMALL FAUNA 2.0.4 item 6 (SF2-6). The pure gate for an animal that goes quiet in the cold: {@link #active} for a stock's
 * {@code when} (no stock under a week temperature) and {@link #goHome} for an animal already out that should head for its
 * hole, den or roost. The two differ by a dead band of {@link #BAND_C} so an animal does not flap at the threshold (the rule of
 * {@code BeeColdGate}): between {@code from - BAND_C} and {@code from} a new one does not appear and one already out keeps
 * going. {@code tWeek} is the week temperature of {@code FaunaClimate.Reading} at the animal's own height, in degrees C.
 */
public final class Dormancy {
    /** Width of the dead band under {@code from}, degrees C. */
    public static final double BAND_C = 2.0;

    private Dormancy() {}

    /** True when the week is warm enough for the species to be about: {@code tWeek >= from}. A NaN week is not active. */
    public static boolean active(double tWeek, double from) {return tWeek >= from;}

    /** True when an animal that is out should go home: {@code tWeek < from - BAND_C}. A NaN week sends nobody home. */
    public static boolean goHome(double tWeek, double from) {return tWeek < from - BAND_C;}
}
