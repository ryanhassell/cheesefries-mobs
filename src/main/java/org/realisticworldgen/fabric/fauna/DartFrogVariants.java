package org.realisticworldgen.fabric.fauna;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;

/** SMALL FAUNA 2.30 (SF2-36). Which MORPH of poison dart frog lives where, pure: every population has its own colour, so the world
 *  is cut into square cells of {@link #CELL} blocks, each given one of the five morphs by a hash of the world seed and the cell, and
 *  a frog takes its place's morph.
 *
 *  Where cells meet, a frog may take the morph of the cell across the NEAREST edge: within {@link #BORDER} blocks of an edge the
 *  chance is {@code .5 * (1 - d / BORDER)} (half at the edge itself, nothing at {@link #BORDER}). Only the nearest edge counts, so a
 *  place has at most TWO morphs, even at a corner where four cells meet ("two at most where cells meet"). */
public final class DartFrogVariants {
    private DartFrogVariants() {}

    /** The side of a cell (blocks), and how near its edge a place has the neighbour's morph too. */
    public static final int CELL=96,BORDER=8;

    private static long mix(long seed,int cx,int cz) {
        long h=seed^((long)cx*0x9E3779B97F4A7C15L)^((long)cz*0xC2B2AE3D27D4EB4FL);
        h^=h>>>33;h*=0xFF51AFD7ED558CCDL;
        h^=h>>>33;h*=0xC4CEB9FE1A85EC53L;
        h^=h>>>33;
        return h;
    }
    /** The morph of cell (cx, cz). */
    public static DartFrog.Variant ofCell(long seed,int cx,int cz) {
        var all=DartFrog.Variant.values();
        return all[(int)Math.floorMod(mix(seed,cx,cz)>>>8,(long)all.length)];
    }
    public static int cellOf(int block) {return Math.floorDiv(block,CELL);}

    /** The cell across the nearest edge when (x, z) is within {@link #BORDER} of it, else null; {@code out[0]} gets the distance
     *  to that edge. */
    private static int[] neighbour(int x,int z,double[] out) {
        int cx=cellOf(x),cz=cellOf(z);
        int lx=Math.floorMod(x,CELL),lz=Math.floorMod(z,CELL);
        int dx=Math.min(lx,CELL-1-lx),dz=Math.min(lz,CELL-1-lz);
        if(Math.min(dx,dz)>=BORDER) return null;
        if(dx<=dz) {out[0]=dx;return new int[]{lx<CELL/2?cx-1:cx+1,cz};}
        out[0]=dz;
        return new int[]{cx,lz<CELL/2?cz-1:cz+1};
    }
    /** The morphs a frog at (x, z) may have: its cell's, and the neighbour's within {@link #BORDER} of the nearest edge. One or two. */
    public static List<DartFrog.Variant> possible(long seed,int x,int z) {
        var out=new ArrayList<DartFrog.Variant>(2);
        out.add(ofCell(seed,cellOf(x),cellOf(z)));
        var d=new double[1];
        var n=neighbour(x,z,d);
        if(n!=null) {
            var other=ofCell(seed,n[0],n[1]);
            if(!out.contains(other)) out.add(other);
        }
        return out;
    }
    /** The morph of one frog put down at (x, z): its cell's, or with the border chance the neighbour's. */
    public static DartFrog.Variant pick(long seed,int x,int z,RandomSource random) {
        var own=ofCell(seed,cellOf(x),cellOf(z));
        var d=new double[1];
        var n=neighbour(x,z,d);
        if(n==null) return own;
        var other=ofCell(seed,n[0],n[1]);
        double chance=.5*(1-d[0]/BORDER);
        return other!=own&&random.nextDouble()<chance?other:own;
    }
}
