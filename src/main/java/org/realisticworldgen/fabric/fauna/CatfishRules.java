package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;

/** SMALL FAUNA 2.9 (SF-9). The catfish's rules as plain functions of numbers and a block reader, so a test reads each one
 *  without an entity: its size (a giant is a rare roll with a neighbourhood limit), the hours it keeps, and the one bed scan
 *  that finds the deepest water round it.
 *
 *  <h2>The bed scan</h2>
 *  By day a catfish lies in the deepest water within {@link #SCAN_RADIUS} blocks. {@link #deepest} reads every column of that disc
 *  once (about 450 columns, each a short walk down from the water's surface, about 3000 block reads in a pond five deep) and the
 *  catfish does it at most once every {@link #SCAN_EVERY} ticks, never at night. A dozen such scans do not add up to a
 *  tick's worth of one zombie's pathfinding. */
public final class CatfishRules {
    private CatfishRules() {}

    /** How hard the river pushes it: a bed animal, .05 like the crayfish (design 2.2). */
    public static final double COUPLING=.05D;
    /** Hitbox (design 2.1: .8 x .4, 1.4 cods long). */
    public static final float WIDTH=.8F,HEIGHT=.4F;
    /** An ordinary catfish is this much of the model; a giant this much, 2 % of the time, and not within 64 blocks of another. */
    public static final float NORMAL_MIN=.8F,NORMAL_MAX=1.2F,GIANT_MIN=2.0F,GIANT_MAX=2.6F;
    public static final float GIANT_CHANCE=.02F;
    public static final double GIANT_SPACING=64D;
    /** A catfish this big or bigger is a giant: nothing in the mod takes it and a bucket will not hold it (2.0.6 says 1.4). */
    public static final float GIANT_SCALE=1.6F,BUCKET_MAX_SCALE=1.4F;
    /** The bed scan: how far (blocks), how often (ticks), and the deepest a column is counted (blocks). */
    public static final int SCAN_RADIUS=12,SCAN_EVERY=400,SCAN_DEPTH=32,SURFACE_REACH=24;
    /** A deeper place is worth leaving a place for only by this many blocks. */
    public static final int WORTH_MOVING=2;

    // ---------------------------------------------------------------- size

    /** The size of one new catfish. {@code giantNear}: another giant lives within {@link #GIANT_SPACING}. A giant is a
     *  {@link #GIANT_CHANCE} roll and never when one is near; everything else is {@link #NORMAL_MIN} to {@link #NORMAL_MAX}. */
    public static float rollScale(RandomSource random,boolean giantNear) {
        if(!giantNear&&random.nextFloat()<GIANT_CHANCE) return GIANT_MIN+random.nextFloat()*(GIANT_MAX-GIANT_MIN);
        return NORMAL_MIN+random.nextFloat()*(NORMAL_MAX-NORMAL_MIN);
    }
    public static boolean normalScale(float scale) {return scale>=NORMAL_MIN&&scale<=NORMAL_MAX;}
    public static boolean isGiant(float scale) {return scale>=GIANT_SCALE;}
    /** A bucket takes only a catfish under 1.4. */
    public static boolean bucketable(float scale) {return scale<BUCKET_MAX_SCALE;}

    // ---------------------------------------------------------------- hours

    /** Night is the clock's dusk to dawn, the stock's own rule (12300 to 23850 of a 24000 day). */
    public static boolean night(long clock) {return SmallFaunaStock.Rules.night(clock);}

    // ---------------------------------------------------------------- the deepest water

    /** A place on the bed: the cell just above it, how deep the water is there, and how many of the eight columns round it are
     *  as deep (its ROOM: 8 is the middle of a pit, 3 its corner, 0 a lone shaft). */
    public record Spot(int x,int y,int z,int depth,int room) {
        public BlockPos pos() {return new BlockPos(x,y,z);}
    }

    /** Whether {@code candidate} is a better place than {@code best}: deeper; else with more room round it (the middle of a hole,
     *  not its rim, where a catfish's own width would hang over the edge); else nearer {@code from}. */
    static boolean better(Spot candidate,Spot best,double fromX,double fromZ) {
        if(best==null) return true;
        if(candidate.depth()!=best.depth()) return candidate.depth()>best.depth();
        if(candidate.room()!=best.room()) return candidate.room()>best.room();
        return dist2(candidate,fromX,fromZ)<dist2(best,fromX,fromZ);
    }
    private static double dist2(Spot s,double fromX,double fromZ) {
        double dx=s.x()+.5-fromX,dz=s.z()+.5-fromZ;
        return dx*dx+dz*dz;
    }

    /** The deepest water within {@link #SCAN_RADIUS} blocks of {@code from}, which must be a water cell; null when it is not.
     *  Depth is counted in the same water level as {@code from}'s own pool: from the top water cell of its column straight down.
     *  Unloaded columns are skipped. Ties go to the roomiest, then the nearest ({@link #better}). */
    public static Spot deepest(LevelReader level,BlockPos from) {
        return deepest(level,from,from);
    }

    /** A sheltered fish measures the surface in the open column, but the disc and tie distances stay centred on the fish. */
    static Spot deepest(LevelReader level,BlockPos from,BlockPos opening) {
        if(!level.getFluidState(from).is(FluidTags.WATER)) return null;
        var m=from.mutable();
        int surface=opening.getY();
        for(int i=0;i<SURFACE_REACH&&level.getFluidState(m.set(opening.getX(),surface+1,opening.getZ())).is(FluidTags.WATER);i++) surface++;
        int r=SCAN_RADIUS,side=2*r+1;
        int[][] depths=new int[side][side];
        int most=0;
        for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
            if(dx*dx+dz*dz>r*r) continue;
            int x=from.getX()+dx,z=from.getZ()+dz;
            if(!level.hasChunkAt(m.set(x,surface,z))) continue;
            int depth=0,y=surface;
            while(depth<SCAN_DEPTH&&level.getFluidState(m.set(x,y,z)).is(FluidTags.WATER)) {depth++;y--;}
            depths[dx+r][dz+r]=depth;
            if(depth>most) most=depth;
        }
        if(most==0) return null;
        Spot best=null;
        double fx=from.getX()+.5,fz=from.getZ()+.5;
        for(int i=1;i<side-1;i++) for(int j=1;j<side-1;j++) {
            if(depths[i][j]!=most) continue;
            int room=0;
            for(int a=-1;a<=1;a++) for(int b=-1;b<=1;b++) if((a!=0||b!=0)&&depths[i+a][j+b]==most) room++;
            var spot=new Spot(from.getX()+i-r,surface-most+1,from.getZ()+j-r,most,room);
            if(better(spot,best,fx,fz)) best=spot;
        }
        // the ring of columns at the very edge of the disc has no neighbours inside the array: read them with room 0
        for(int i=0;i<side;i++) for(int j=0;j<side;j++) {
            if(i>0&&i<side-1&&j>0&&j<side-1) continue;
            if(depths[i][j]!=most) continue;
            var spot=new Spot(from.getX()+i-r,surface-most+1,from.getZ()+j-r,most,0);
            if(better(spot,best,fx,fz)) best=spot;
        }
        return best;
    }

    /** Whether a scan result is worth leaving the current place for: the target must be deeper by {@link #WORTH_MOVING}. */
    public static boolean worthMoving(int currentDepth,int foundDepth) {return foundDepth>=currentDepth+WORTH_MOVING;}
}
