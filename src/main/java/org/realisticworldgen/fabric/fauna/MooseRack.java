package org.realisticworldgen.fabric.fauna;

/** BIG FAUNA BF-B2 (1.3). THE BULL MOOSE'S ANTLERS BY THE LOCAL MONTH. A real bull's palmate antlers are hard from September to
 *  December (the rut, then they drop), gone from January to March, and growing in velvet from April to August. The state is a pure
 *  function of the animal's OWN hemisphere's year phase ({@code Seasons.localPhase}: the far side of the equator is half a year out
 *  of step), so a southern bull carries its velvet in the northern winter.
 *
 *  <p>The year phase runs 0 to 1 from the turn of the northern spring, so phase 0 is about 20 March ({@link #EQUINOX} of the way
 *  through the calendar year, 79 of 365 days). The twelve months are equal twelfths of the calendar year. Cows and calves never
 *  carry a rack ({@link Moose#rack()}); this class only says what a bull's is. */
public enum MooseRack {
    /** Shed: January to March. */
    NONE,
    /** Growing, furred: April to August. */
    VELVET,
    /** Bare bone, polished: September to December. */
    HARD;

    /** How far through the calendar year the turn of the northern spring (phase 0) falls: 20 March, day 79 of 365. */
    public static final double EQUINOX=79.0/365.0;
    /** The first calendar month (0 = January) of the velvet and of the hard rack. */
    public static final int VELVET_FROM=3,HARD_FROM=8;

    /** The calendar month, 0 (January) to 11 (December), of a local year phase. */
    public static int month(float localPhase) {
        double f=(localPhase+EQUINOX)%1.0;
        if(f<0) f+=1.0;
        return Math.min(11,(int)(f*12.0));
    }
    /** What a bull carries in this month (0 = January). */
    public static MooseRack inMonth(int month) {
        if(month<VELVET_FROM) return NONE;
        return month<HARD_FROM?VELVET:HARD;
    }
    /** What a bull carries at this local year phase. */
    public static MooseRack at(float localPhase) {return inMonth(month(localPhase));}
}
