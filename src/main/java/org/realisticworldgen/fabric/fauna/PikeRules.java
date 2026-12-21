package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;

/** MORE FAUNA MF-B18 (design/more-fauna/pike.md 4 to 9). THE NORTHERN PIKE'S PURE RULES: the numbers, the size roll, the cover
 *  predicate, the creep-coil-lunge timing, the render mode and what is hidden. Nothing here touches a level or an entity, so a
 *  test drives each rule on its own; {@link Pike} and {@link PikeContent} wire them to the world. */
public final class PikeRules {
    private PikeRules() {}

    // ---------------------------------------------------------------- size and place

    /** The hitbox at SCALE 1 (pike.md 3: the mod's fish, width about the length of the body): .75 by .3. */
    public static final float WIDTH=.75F,HEIGHT=.3F;
    /** The size roll: SCALE uniform in this range (a fish of .53 to .98 m). */
    public static final float SCALE_MIN=.70F,SCALE_MAX=1.30F;
    /** The thermal band of the column rule (boreal to cool temperate, pike.md 4). */
    public static final double COLDEST=-.38D,WARMEST=.15D;
    /** The river's push on it, the perch's coupling. */
    public static final double COUPLING=.35D;
    /** Ticks an otter takes to eat one in its jaws (a perch is 60, a catfish 110, a salmon 140). */
    public static final int OTTER_EAT_TICKS=110;

    /** The size roll of a new pike. */
    public static float rollScale(RandomSource random) {
        return SCALE_MIN+random.nextFloat()*(SCALE_MAX-SCALE_MIN);
    }
    /** Whether a scale is one a pike can have (a bucket's remembered size is checked against it). */
    public static boolean validScale(float scale) {return scale>=SCALE_MIN-1e-3F&&scale<=SCALE_MAX+1e-3F;}

    /** The column rule on its parts, pure: the thermal band AND (a pond column, OR a river bank with no RUN current within reach). */
    public static boolean column(double thermal,boolean pond,boolean riverBank,boolean runNear) {
        if(thermal<COLDEST||thermal>WARMEST) return false;
        return pond||(riverBank&&!runNear);
    }

    // ---------------------------------------------------------------- the strike

    /** Blocks a tick: the cruise, the creep at a quarter of it, the flight burst at two and a half times it. */
    public static final double CRUISE=.12D,CREEP_SPEED=CRUISE*.25D,FLEE_SPEED=CRUISE*2.5D;
    /** The take reach (the lunge's, as {@code SnapPreyGoal} takes it) and how much wider than that the ONE scan box looks. */
    public static final double REACH=2.5D,WIDEN=2.5D;
    /** After any strike, hit or miss, no scan at all for this many ticks (1.5 to 3 minutes). */
    public static final int COOLDOWN_MIN=1800,COOLDOWN_MAX=3600;
    /** The longest creep, the tell (an S held, still), and the swallow after a take, in ticks. */
    public static final int CREEP_MAX=80,COIL_TICKS=10,SWALLOW_TICKS=30;
    /** Below this speed (blocks a tick) it is holding still: a strike starts only from a hold. */
    public static final double HOLD_SPEED=.02D;
    /** The flinch of the other prey fish: one kick this strong, straight away, to fish within this many blocks. */
    public static final double FLINCH=.25D,FLINCH_RANGE=4D;
    /** The flight from an otter or a heron: ticks, and how far past its flight distance it counts. */
    public static final int FLEE_FOR=30;

    /** Whether the pike is holding still enough to strike from. */
    public static boolean holdingStill(double speedSqr) {return speedSqr<HOLD_SPEED*HOLD_SPEED;}

    /** Night: no strikes, and the lurk is a rest low over the bed (the stock's clock, {@code SmallFaunaStock.Rules.night}). */
    public static boolean night(long clock) {return SmallFaunaStock.Rules.night(clock);}

    /** One strike, as a clock: CREEP toward a prey seen beyond the take reach, COIL (the tell, {@link #COIL_TICKS} ticks, still),
     *  then LUNGE (the 6 ticks {@code SnapPreyGoal} owns). A prey already inside reach starts at COIL. */
    public static final class Hunt {
        public enum Phase {NONE,CREEP,COIL,LUNGE}
        private Phase phase=Phase.NONE;
        private int ticks;
        public Phase phase() {return phase;}
        public int ticks() {return ticks;}
        /** A strike begins on a prey that is {@code inReach} (COIL) or beyond it (CREEP). */
        public void begin(boolean inReach) {phase=inReach?Phase.COIL:Phase.CREEP;ticks=0;}
        /** One tick. {@code inReach}: the prey is within take reach now. Returns the phase it is in now; NONE after a creep that
         *  ran out without getting within reach (the strike gave up), LUNGE once the coil has been held its full ticks. */
        public Phase tick(boolean inReach) {
            switch(phase) {
                case CREEP -> {
                    ticks++;
                    if(inReach) {phase=Phase.COIL;ticks=0;}
                    else if(ticks>=CREEP_MAX) {phase=Phase.NONE;ticks=0;}
                }
                case COIL -> {
                    ticks++;
                    if(ticks>COIL_TICKS) {phase=Phase.LUNGE;ticks=0;}
                }
                default -> {}
            }
            return phase;
        }
        public void reset() {phase=Phase.NONE;ticks=0;}
    }

    // ---------------------------------------------------------------- the render mode (pike.md 9)

    /** The mode on its parts, pure. Out of water it flops; a flight outranks everything in water; then the strike's own phases;
     *  then the swallow; then a hold in cover (a REST at night). A still pike on a bare bed hovers in sight by day. */
    public static Pike.Mode mode(boolean inWater,boolean fleeing,Hunt.Phase hunt,int swallowLeft,boolean night,boolean holding,double speedSqr) {
        if(!inWater) return Pike.Mode.FLOP;
        if(fleeing) return Pike.Mode.FLEE;
        switch(hunt) {
            case CREEP: return Pike.Mode.CREEP;
            case COIL: return Pike.Mode.COIL;
            case LUNGE: return Pike.Mode.STRIKE;
            default: break;
        }
        if(swallowLeft>0) return Pike.Mode.SWALLOW;
        if(holding) return night?Pike.Mode.REST:Pike.Mode.LURK;
        if(holdingStill(speedSqr)) return night?Pike.Mode.REST:Pike.Mode.HOVER;
        return Pike.Mode.SWIM;
    }

    /** Concealed (MF-G0's {@code Concealed}): lying in cover, creeping, or in the coil; revealed from the first lunge tick. */
    public static boolean concealed(Pike.Mode mode) {
        return mode==Pike.Mode.LURK||mode==Pike.Mode.CREEP||mode==Pike.Mode.COIL;
    }

    // ---------------------------------------------------------------- cover (pike.md 5)

    /** What one block read says about a cell, as bits: water in it, a bulrush part, a floating plant (lily pad, flowering lily
     *  pad, duckweed), a seagrass, tall seagrass or kelp, or a block it cannot swim through. One read per cell. */
    public static final int WATER=1,BULRUSH=2,FLOATING=4,SEA_PLANT=8,SOLID=16;

    /** How far above the cell a floating plant still covers it. */
    public static final int FLOATING_UP=3;
    /** How near the bed counts as "low over the bed" for the rest and for the no-cover fallback. */
    public static final int BED_WITHIN=2;

    /** COVER, pure: a water cell where a bulrush (any part) or a seagrass/kelp stands in it or in a side cell, or where a lily pad,
     *  flowering lily pad or duckweed lies within {@link #FLOATING_UP} cells above it. At most 8 reads (the cell, four sides, three
     *  above). {@code bits} answers the kind bits of a position. */
    public static boolean cover(java.util.function.ToIntFunction<BlockPos> bits,BlockPos cell) {
        int here=bits.applyAsInt(cell);
        if((here&WATER)==0) return false;
        if((here&(BULRUSH|SEA_PLANT))!=0) return true;
        for(var side:net.minecraft.core.Direction.Plane.HORIZONTAL) {
            if((bits.applyAsInt(cell.relative(side))&(BULRUSH|SEA_PLANT))!=0) return true;
        }
        for(int k=1;k<=FLOATING_UP;k++) {
            int above=bits.applyAsInt(cell.above(k));
            if((above&FLOATING)!=0) return true;
            if((above&WATER)==0) break;
        }
        return false;
    }
    /** The fallback when there is no cover in reach: a water cell with the bed within {@link #BED_WITHIN} below it. */
    public static boolean nearBed(java.util.function.ToIntFunction<BlockPos> bits,BlockPos cell) {
        if((bits.applyAsInt(cell)&WATER)==0) return false;
        for(int k=1;k<=BED_WITHIN;k++) {
            int below=bits.applyAsInt(cell.below(k));
            if((below&SOLID)!=0) return true;
            if((below&WATER)==0) return false;
        }
        return false;
    }

    /** Recheck the claimed patch on approach and while settled. Repick at dawn and dusk. */
    static final class Shelter {
        private final boolean plants;
        private boolean dark;
        private int checked;

        Shelter(boolean plants) {this.plants=plants;}

        boolean accepts(java.util.function.ToIntFunction<BlockPos> bits,BlockPos cell,boolean night) {
            return plants?lurkCell(bits,cell,night):nearBed(bits,cell);
        }

        void chosen(int tick,boolean night) {
            checked=tick;
            dark=night;
        }

        boolean keep(java.util.function.ToIntFunction<BlockPos> bits,BlockPos cell,int tick,boolean night,
                     boolean settled,net.minecraft.world.phys.Vec3 position) {
            if(dark!=night||settled&&!cell.closerToCenterThan(position,1))return false;
            if(tick-checked<10)return true;
            checked=tick;
            return accepts(bits,cell,night);
        }
    }

    /** The lurk's cell by day: cover. By night: cover that is also low over the bed (the rest). */
    public static boolean lurkCell(java.util.function.ToIntFunction<BlockPos> bits,BlockPos cell,boolean night) {
        return cover(bits,cell)&&(!night||nearBed(bits,cell));
    }
}
