package org.realisticworldgen.fabric.fauna;

/** BIG FAUNA BF-B5 (1.6). THE SAIGA'S COAT BY THE LOCAL MONTH. One rig, two coats: sandy cinnamon in summer, thick and nearly white in
 *  winter. Like the moose's rack ({@link MooseRack}) the coat is a pure function of the animal's OWN hemisphere's year phase
 *  ({@code Seasons.localPhase}: the far side of the equator is half a year out of step), so a southern saiga wears its white coat in
 *  the northern summer. The calendar helper is the moose's ({@link MooseRack#month}): phase 0 is about 20 March, the months are equal
 *  twelfths.
 *
 *  <p>The summer coat is worn April to October, the winter coat November to March (a real saiga moults in between, but the rig has two
 *  coats and each month is one of them). The early-winter rut is November and December ({@link #rut}). */
public enum SaigaCoat {
    SUMMER,
    WINTER;

    /** The first calendar month (0 = January) of the winter coat in the autumn, and the last (inclusive) in the spring. */
    public static final int WINTER_FROM=10,WINTER_TO=2;
    /** The rut: November and December. */
    public static final int RUT_FROM=10,RUT_TO=11;

    /** The coat worn in a calendar month (0 = January). */
    public static SaigaCoat inMonth(int month) {
        return month>=WINTER_FROM||month<=WINTER_TO?WINTER:SUMMER;
    }
    /** The coat worn at this local year phase. */
    public static SaigaCoat at(float localPhase) {return inMonth(MooseRack.month(localPhase));}
    /** Whether the calendar month is in the early-winter rut. */
    public static boolean rutMonth(int month) {return month>=RUT_FROM&&month<=RUT_TO;}
    /** Whether the local year phase is in the rut. */
    public static boolean rut(float localPhase) {return rutMonth(MooseRack.month(localPhase));}
}
