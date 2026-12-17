package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import org.realisticworldgen.fabric.RiverLee;
import org.realisticworldgen.fabric.mob.SalmonSwim;
import org.realisticworldgen.planet.RiverFlowLaw.SpeedClass;

/** SMALL FAUNA 2.6 (SF-6). THE BROOK TROUT'S RULES, pure: the numbers and the small functions the entity and its goals call,
 *  so every one can be asked in a test without an animal.
 *
 *  <h2>What a trout does</h2>
 *  <ul>
 *  <li><b>HOLD.</b> In FAST or RAPID water it finds the slack behind a rock within {@link #LEE_REACH} blocks ({@link #leeNear},
 *      the {@link RiverLee} pocket search the salmon run uses) and holds station there, nose upstream. The holding law is a
 *      PD controller on the speed it swims relative to the water ({@link #stationSpeed}); the water's push on it is
 *      the river's own, scaled by the trout's coupling {@link #COUPLING}.</li>
 *  <li><b>DART.</b> Every {@link #DART_MIN} to {@link #DART_MAX} ticks it darts 1 to 2 blocks and comes back ({@link #dartDistance}).</li>
 *  <li><b>LEAP.</b> At a step in the bed (the water surface rises 1+ block within 3 blocks upstream, {@link #stepAhead}) it
 *      jumps upstream 1 to 1.5 blocks high ({@link #apex}), one chance in {@link #LEAP_ODDS} ticks. Never anywhere else.</li>
 *  </ul> */
public final class BrookTroutRules {
    private BrookTroutRules() {}

    // ---------------------------------------------------------------- the water it holds in

    /** How strongly the river moves a trout: the fish coupling of the tagged swimmers (design 2.2). */
    public static final double COUPLING=.35;
    /** The slowest free stream (blocks per tick) it holds station in: the lower edge of FAST. Slower water it only faces upstream. */
    public static final double HOLD_FLOW=SpeedClass.FAST.min;
    /** The weakest current it turns its nose to (the rheotaxis of the other river fish). */
    public static final double FACE_FLOW=.01;
    /** How far from where it is, in blocks, it looks for a lee. */
    public static final int LEE_REACH=6;
    /** A trout within this many blocks of its station counts as holding it (the card: within 1.5). */
    public static final double STATION_SLACK=.6,STATION_LIMIT=1.5;

    /** Whether the water holds it: the free stream (physical, no strength rule) at or over FAST. */
    public static boolean holds(double freeStream) {return freeStream>=HOLD_FLOW;}
    /** Whether it turns into the current at all. */
    public static boolean faces(double freeStream) {return freeStream>=FACE_FLOW;}

    /** The current that pushes it DOWNSTREAM, blocks per tick: {@code k c (1 - .8 L)} (the river push law, 3.3.1). */
    public static double pushDown(double freeStream,double lee) {return COUPLING*SalmonSwim.effective(freeStream,lee);}

    // ---------------------------------------------------------------- holding station (a PD controller)

    /** Proportional and derivative gain of the hold, and the most it ever swims relative to the water (a burst). */
    public static final double KP=.08,KD=.6,BURST=SalmonSwim.BURST;
    /** The gentle station-keeping wiggle: a few thousandths of a block per tick, one period in {@link #WIGGLE_TICKS}. */
    public static final double WIGGLE=.004;
    public static final int WIGGLE_TICKS=64;

    /** The speed relative to the water it swims at this tick: enough to cancel the push, less what its offset upstream of the
     *  station and its last displacement ask (it eases off when ahead, swims harder when behind), plus the wiggle; never under
     *  0 (a fish cannot swim backwards) and never over a burst. {@code offset} is upstream positive. */
    public static double stationSpeed(double pushDown,double offset,double lastDisplacement,long tick) {
        double wiggle=WIGGLE*Math.sin(tick*(2*Math.PI/WIGGLE_TICKS));
        double s=pushDown-KP*offset-KD*lastDisplacement+wiggle;
        return Math.max(0,Math.min(BURST,s));
    }

    /** One run of the hold along the river's axis: the offset from the station after each tick (index 0 is the start). The
     *  law above on the very river physics the salmon swim in ({@link SalmonSwim#tick}). */
    public static double[] holdTrace(double freeStream,double lee,int ticks,double startOffset) {
        double down=pushDown(freeStream,lee);
        double[] out=new double[ticks+1];
        double x=startOffset,v=0,disp=0;
        out[0]=x;
        for(int t=0;t<ticks;t++) {
            double s=stationSpeed(down,x,disp,t);
            var move=SalmonSwim.tick(v,down,s);
            x+=move.displacement();v=move.velocity();disp=move.displacement();
            out[t+1]=x;
        }
        return out;
    }

    // ---------------------------------------------------------------- the lee

    /** A water cell: fluid of the water tag. */
    static boolean water(BlockGetter level,BlockPos pos) {return level.getFluidState(pos).is(FluidTags.WATER);}

    /** The nearest lee within {@link #LEE_REACH} blocks upstream (and two to the side): the slack water behind a block, as
     *  {@link RiverLee#pocketNear} finds it, looked for from the fish and from three blocks upstream of it. Null when there is
     *  none. At most 2 x 15 block reads and 3 water reads. {@code (ux,uz)} is the unit UPSTREAM cell step. */
    public static BlockPos leeNear(BlockGetter level,BlockPos at,int ux,int uz) {
        for(int base=0;base<=3;base+=3) {
            var from=at.offset(ux*base,0,uz*base);
            if(base>0&&!water(level,from)) break;
            long pocket=RiverLee.pocketNear(level,from,ux,uz,-uz,ux);
            if(pocket==Long.MIN_VALUE) continue;
            var cell=BlockPos.of(pocket);
            if(water(level,cell)) return cell;
        }
        return null;
    }

    // ---------------------------------------------------------------- the dart

    public static final int DART_MIN=200,DART_MAX=400,DART_TICKS=12;
    /** The ticks to the next dart. */
    public static int nextDart(RandomSource random) {return DART_MIN+random.nextInt(DART_MAX-DART_MIN+1);}
    /** How far out a dart goes, from a uniform draw in [0,1): 1 to 2 blocks. */
    public static double dartDistance(float roll) {return 1+Math.min(.999,Math.max(0,roll));}

    // ---------------------------------------------------------------- the leap

    /** One chance in this many ticks, per fish, at a step (the card); asked every {@link #LEAP_CHECK} ticks. */
    public static final int LEAP_ODDS=6000,LEAP_CHECK=10;
    /** The launch speed, blocks per tick up: 1 to 1.5 blocks high ({@link #apex}). */
    public static final double LEAP_VY_MIN=.38,LEAP_VY_MAX=.46,LEAP_FORWARD=.20;
    /** How high a launch at {@code vy} rises in air, in blocks (vanilla gravity .08, drag .98). */
    public static double apex(double vy) {
        double y=0,v=vy,best=0;
        for(int t=0;t<200&&v>0;t++) {y+=v;best=Math.max(best,y);v=(v-.08)*.98;}
        return best;
    }
    /** The launch speed, from a uniform draw in [0,1). */
    public static double leapVy(float roll) {return LEAP_VY_MIN+(LEAP_VY_MAX-LEAP_VY_MIN)*Math.min(1,Math.max(0,roll));}
    /** The chance at one leap check: {@code LEAP_CHECK / LEAP_ODDS}, so a fish leaps once in {@link #LEAP_ODDS} ticks. */
    public static boolean leapRoll(RandomSource random) {return random.nextInt(LEAP_ODDS/LEAP_CHECK)==0;}
    /** THE RULE: it leaps only at a step in the bed, and only after the roll. */
    public static boolean leaps(boolean step,boolean roll) {return step&&roll;}

    /** The top water cell of the column at (x, z) seen from {@code yTop} down to {@code yBottom}, or MIN_VALUE for none. */
    static int surfaceY(BlockGetter level,int x,int z,int yTop,int yBottom) {
        var cell=new BlockPos.MutableBlockPos();
        for(int y=yTop;y>=yBottom;y--) if(water(level,cell.set(x,y,z))) return y;
        return Integer.MIN_VALUE;
    }
    /** A STEP AHEAD: within 3 columns upstream the water surface stands 1 or more blocks higher than at the fish. The fish's own
     *  surface and each upstream column's surface are the top water cells found within 3 above and 1 below the fish. At most
     *  4 columns of 5 reads. {@code (ux,uz)} is the unit UPSTREAM cell step. */
    public static boolean stepAhead(BlockGetter level,BlockPos at,int ux,int uz) {
        int own=surfaceY(level,at.getX(),at.getZ(),at.getY()+3,at.getY());
        if(own==Integer.MIN_VALUE) return false;
        for(int d=1;d<=3;d++) {
            int up=surfaceY(level,at.getX()+ux*d,at.getZ()+uz*d,at.getY()+4,at.getY()-1);
            if(up!=Integer.MIN_VALUE&&up-own>=1) return true;
        }
        return false;
    }
    /** The y of the fish's own surface, MIN_VALUE if it is not in water: how far it must rise before a leap. */
    public static int ownSurface(BlockGetter level,BlockPos at) {return surfaceY(level,at.getX(),at.getZ(),at.getY()+3,at.getY());}
}
