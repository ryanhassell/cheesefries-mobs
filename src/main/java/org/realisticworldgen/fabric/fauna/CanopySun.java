package org.realisticworldgen.fabric.fauna;

/** Horizontal displacement per vertical block toward the sun during the warm part of the day. */
public final class CanopySun {
    private CanopySun() {}
    public static double slope(long time) {
        int local=Math.floorMod(time,24000);
        return local<2400||local>9600?Double.NaN:Math.tan((6000-local)*Math.PI/12000);
    }
}
