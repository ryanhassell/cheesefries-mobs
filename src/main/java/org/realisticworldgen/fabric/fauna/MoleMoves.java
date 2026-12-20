package org.realisticworldgen.fabric.fauna;

import net.minecraft.util.RandomSource;

/** SMALL FAUNA 2.6 (SF2-12). The timetable of a mole that comes to the surface, pure so a test runs it a thousand times.
 *
 *  A mole pops out of the soil ({@link Phase#RISE}, {@link #RISE} ticks), shuffles 2 to 5 blocks sniffing ({@link Phase#ACTIVE}), and
 *  digs in ({@link Phase#DIG}, {@link #DIG} ticks) and is gone ({@link Phase#GONE}). It starts to dig at a moment drawn once from
 *  {@link #DIG_FROM_MIN} to {@link #DIG_FROM_MAX}, so it is gone by tick {@link #HARD_LIMIT} at the very latest (the design: "digs in
 *  within 400 ticks"); a fright (hurt, or a player within {@link #FRIGHT}) starts the dig at once. A mole that something asked to
 *  stay (a name tag) never digs by the clock. */
public final class MoleMoves {
    private MoleMoves() {}

    public static final int RISE=10,DIG=20,HARD_LIMIT=400,DIG_FROM_MIN=200,DIG_FROM_MAX=380;
    /** A player nearer than this sends it back down. */
    public static final double FRIGHT=3;
    /** How far it shuffles in all, in blocks. */
    public static final int WALK_MIN=2,WALK_MAX=5;
    /** A pause between legs of the shuffle, in ticks: 20 to 60. */
    public static final int SNIFF_MIN=20,SNIFF_SPREAD=41;
    /** A leg is 1 to 3 blocks. */
    public static final int LEG_MIN=1,LEG_SPREAD=3;
    /** The speed modifier of the shuffle (times the animal's own speed). */
    public static final double PADDLE_SPEED=.25;

    public enum Phase {RISE,ACTIVE,DIG,GONE}

    public static int sniffTicks(RandomSource random) {return SNIFF_MIN+random.nextInt(SNIFF_SPREAD);}
    public static int legBlocks(RandomSource random) {return LEG_MIN+random.nextInt(LEG_SPREAD);}

    public static final class Cycle {
        private final int digFrom;
        private final double walkBlocks;
        private int age,digAge=-1;
        private double walked;

        public Cycle(RandomSource random) {
            digFrom=DIG_FROM_MIN+random.nextInt(DIG_FROM_MAX-DIG_FROM_MIN+1);
            walkBlocks=WALK_MIN+random.nextInt(WALK_MAX-WALK_MIN+1);
        }
        public int age() {return age;}
        public int digFrom() {return digFrom;}
        public double walkBlocks() {return walkBlocks;}
        public double walked() {return walked;}
        public Phase phase() {
            if(digAge>=DIG) return Phase.GONE;
            if(digAge>=0) return Phase.DIG;
            return age<RISE?Phase.RISE:Phase.ACTIVE;
        }
        /** One tick. {@code frightened}: a fright now; {@code stay}: something asked it to stay, so the clock and a fright do not dig. */
        public void tick(boolean frightened,boolean stay) {
            age++;
            if(digAge>=0) {digAge++;return;}
            if(stay) return;
            if(frightened||age>=digFrom) digAge=0;
        }
        /** It walked this far (blocks). */
        public void walked(double blocks) {walked+=Math.max(0,blocks);}
        /** Whether it still has shuffling to do: surfaced, not digging, and under its walking budget. */
        public boolean mayWalk() {return phase()==Phase.ACTIVE&&walked<walkBlocks;}
        /** 0..1: how far out of the soil (it is 1 from the end of the rise). */
        public float surface() {return digAge>=0?1F:Math.min(1F,age/(float)RISE);}
        /** 0..1: how far through the dig. */
        public float dig() {return digAge<0?0F:Math.min(1F,digAge/(float)DIG);}
    }
}
