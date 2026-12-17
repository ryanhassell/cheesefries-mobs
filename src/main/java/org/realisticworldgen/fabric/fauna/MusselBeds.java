package org.realisticworldgen.fabric.fauna;

/** MORE FAUNA MF-B19 (freshwater_mussel.md 4). THE PLACES FRESHWATER MUSSELS LIVE. The world is cut into 8 by 8 cells; a hash of
 *  the world seed and the cell gives each cell a {@link #CHANCE} of one bed patch, with its centre anywhere in the cell and a
 *  radius of {@link #RADIUS_MIN} to {@link #RADIUS_MAX} blocks. A bed is a PLACE: the same seed gives the same patches on every
 *  visit (the stock puts the bodies down again, for a body is never saved), so a player who comes back to a gravel bar finds the
 *  bed where it was. Pure: no level, no random source, only the seed and two integers. About 15 to 35 percent of the habitat is
 *  bed, so the stock finds one within a few looks. A patch may reach into the next cell, so {@link #inBed} reads the cell and its
 *  eight neighbours. */
public final class MusselBeds {
    private MusselBeds() {}

    /** The cell edge, blocks. */
    public static final int CELL=8;
    /** The chance a cell holds a patch. */
    public static final double CHANCE=.60;
    /** The patch radius, blocks. */
    public static final double RADIUS_MIN=2,RADIUS_MAX=3;

    /** A 64-bit mix of the seed and a cell (splitmix64's finaliser over a combined word). */
    static long hash(long seed,int cx,int cz) {
        long h=seed^(cx*0x9E3779B97F4A7C15L)^(cz*0xC2B2AE3D27D4EB4FL);
        h=(h^(h>>>30))*0xBF58476D1CE4E5B9L;
        h=(h^(h>>>27))*0x94D049BB133111EBL;
        return h^(h>>>31);
    }
    /** A unit-interval number from 16 bits of a hash, starting at {@code shift}. */
    private static double unit(long h,int shift) {return ((h>>>shift)&0xFFFF)/65536.0;}

    /** Whether this cell holds a bed patch. */
    public static boolean hasPatch(long seed,int cx,int cz) {return unit(hash(seed,cx,cz),0)<CHANCE;}
    /** The patch centre x (world blocks) of a cell that has one. */
    public static double centreX(long seed,int cx,int cz) {return cx*CELL+unit(hash(seed,cx,cz),16)*CELL;}
    /** The patch centre z (world blocks) of a cell that has one. */
    public static double centreZ(long seed,int cx,int cz) {return cz*CELL+unit(hash(seed,cx,cz),32)*CELL;}
    /** The patch radius of a cell that has one. */
    public static double radius(long seed,int cx,int cz) {
        return RADIUS_MIN+unit(hash(seed,cx,cz),48)*(RADIUS_MAX-RADIUS_MIN);
    }

    /** Whether the block column {@code (x,z)} lies inside a bed patch of this world. */
    public static boolean inBed(long seed,int x,int z) {
        int cx=Math.floorDiv(x,CELL),cz=Math.floorDiv(z,CELL);
        double px=x+.5,pz=z+.5;
        for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++) {
            int qx=cx+dx,qz=cz+dz;
            if(!hasPatch(seed,qx,qz)) continue;
            double ex=px-centreX(seed,qx,qz),ez=pz-centreZ(seed,qx,qz),r=radius(seed,qx,qz);
            if(ex*ex+ez*ez<=r*r) return true;
        }
        return false;
    }
}
