package org.realisticworldgen.fabric.fauna;

/** SF2-7. WHEN A PERCHED BIRD GOES UP: a player within the species' {@code flush} distance, and within half of it when
 *  the player sneaks. A pure rule, so each species' distance is tested at its boundary without a world. */
public final class Flush {
    private Flush() {}

    /** A sneaking player is let this much closer. */
    public static final double SNEAK=.5;

    /** The distance inside which a player at {@code flush} flushes the bird. */
    public static double reach(double flush,boolean sneaking) {return sneaking?flush*SNEAK:flush;}

    public static boolean should(double distance,boolean sneaking,double flush) {return distance<=reach(flush,sneaking);}
}
