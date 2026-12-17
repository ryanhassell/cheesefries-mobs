package org.realisticworldgen.fabric.mob;

/** BD-2 (BEAR-DENS 5.5). WHAT WAKES A SLEEPER IN ITS DEN, as pure state so a test needs no level.
 *
 *  The animal asks every {@link #CHECK_EVERY} ticks, only while it is asleep in a den: is a player (not creative, not a spectator) within
 *  {@link #radius} with a line of sight to it, and is the block light at its cell over {@link #DARK}? A player accumulates a count of
 *  checks ({@link #PLAYER_CHECKS} of them are 60 ticks) and loses one a check while away; light must hold {@link #LIGHT_CHECKS} checks in a
 *  row (40 ticks, a torch carried in). Sneaking closes the distance the sleeper notices from {@link #DISTURB} to {@link #DISTURB_SNEAK}. */
public final class DenDisturbance {
    /** The nearest-player query, the waking distance walking and sneaking, in blocks. */
    public static final double WATCH=8,DISTURB=6,DISTURB_SNEAK=3;
    /** Ticks between checks; checks of a player near that wake it (60 ticks); checks of light that wake it (40 ticks); the dark limit. */
    public static final int CHECK_EVERY=20,PLAYER_CHECKS=3,LIGHT_CHECKS=2,DARK=7;
    public enum Wake {NONE,PLAYER,LIGHT}

    private int player,light;

    /** How near a player must come to be noticed. */
    public static double radius(boolean sneaking) {return sneaking?DISTURB_SNEAK:DISTURB;}
    /** Whether a player at that squared distance counts as near this check: inside the radius, and in sight. */
    public static boolean near(double distanceSq,boolean sneaking,boolean lineOfSight) {
        double r=radius(sneaking);
        return lineOfSight&&distanceSq<r*r;
    }
    /** One check. Returns what wakes the sleeper, or {@link Wake#NONE}. */
    public Wake check(boolean playerNear,boolean lit) {
        player=playerNear?player+1:Math.max(0,player-1);
        light=lit?light+1:0;
        if(player>=PLAYER_CHECKS) return Wake.PLAYER;
        if(light>=LIGHT_CHECKS) return Wake.LIGHT;
        return Wake.NONE;
    }
    public void reset() {player=0;light=0;}
    public int playerChecks() {return player;}
}
