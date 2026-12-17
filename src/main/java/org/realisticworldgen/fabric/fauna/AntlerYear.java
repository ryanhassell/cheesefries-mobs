package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.planet.season.RabbitCoatRule;
import org.realisticworldgen.planet.season.SeasonCoat;

import java.util.UUID;

/** MORE FAUNA MF-B1 (red_deer.md 5). THE ANTLER YEAR, pure: what a stag's rack looks like at a local year phase, and which antlers a
 *  change of stage casts. SHARED-CANDIDATE: a sister cycle (the BF moose's) may call it; nothing here names the red deer but the
 *  numbers of its calendar.
 *
 *  <p>The calendar, on {@code Seasons.localPhase} (the hemisphere's own: the far side of the equator is half a year out of step;
 *  phase 0 is about 1 March, red_deer.md 5): each stag casts on its OWN day, {@code c = .02 + .12 u} with {@code u} from its UUID.
 *  <pre>
 *  HARD    .44 up to c          the full rack, hard skin
 *  HALF    c to c + .006        one antler only (a day or two); the side comes from the UUID
 *  CAST    c + .006 to c + .03  no antlers, two pale pedicles
 *  BUD     c + .03 to .25       short velvet antlers
 *  VELVET  .25 to .44           the full shape in velvet
 *  </pre>
 *  The rut is .55 to .67, hard stags only.
 *
 *  <p>Casting is a count of what is lost: a stag in HARD carries two hard antlers, in HALF one, in any other stage none. A step
 *  from one stage to another casts the difference, so HARD to HALF casts one, HALF to CAST one, a time jump past the whole window
 *  (a {@code /season} command, a night's sleep) casts both at once, and a reload casts nothing: the {@link Tracker} is saved with
 *  the deer and a deer that loads already in CAST has nothing left to cast. */
public final class AntlerYear {
    private AntlerYear() {}

    public enum Stage {
        HARD,HALF,CAST,BUD,VELVET;
        /** Hard antlers on the head: the ones a change of stage may cast. BUD and VELVET antlers are growing and are never cast. */
        public int hard() {return this==HARD?2:this==HALF?1:0;}
    }

    /** The phase at which the hard rack begins, the earliest cast moment, how much later the latest is, the length of the HALF and
     *  of the CAST windows (from the cast moment), and the phase at which the velvet is full. */
    public static final double HARD_FROM=.44,CAST_BASE=.02,CAST_SPREAD=.12,HALF_LEN=.006,CAST_LEN=.03,VELVET_FROM=.25;
    /** The rut, in local phase. */
    public static final double RUT_FROM=.55,RUT_UNTIL=.67;
    /** The winter coat window and the moult shift, as {@code SeasonCoat.inWindow} reads them (red_deer.md 5: .54 to .21). */
    public static final double WINTER_FROM=.54,WINTER_UNTIL=.21;

    /** The cast moment of a stag whose individual number is {@code u}, 0 to 1: {@code .02 + .12 u}. */
    public static double castMoment(double u) {return CAST_BASE+CAST_SPREAD*clamp01(u);}

    /** The stage at a local phase for an individual number {@code u}. */
    public static Stage stageAt(double phase,double u) {
        double p=phase-Math.floor(phase);
        double c=castMoment(u);
        if(p>=c+CAST_LEN) {
            if(p<VELVET_FROM) return Stage.BUD;
            return p<HARD_FROM?Stage.VELVET:Stage.HARD;
        }
        if(p>=c+HALF_LEN) return Stage.CAST;
        if(p>=c) return Stage.HALF;
        return Stage.HARD;
    }

    /** Whether the local phase is inside the rut. */
    public static boolean rut(double phase) {
        double p=phase-Math.floor(phase);
        return p>=RUT_FROM&&p<RUT_UNTIL;
    }
    /** Whether a deer is in the rut: a grown stag whose rack is hard, inside the rut's window. A hind, a calf and a stag in any
     *  other stage never are. */
    public static boolean rutting(boolean grownStag,Stage stage,double phase) {
        return grownStag&&stage==Stage.HARD&&rut(phase);
    }
    /** Whether an animal with this coat shift wears its winter coat at the local phase (a deer moults everywhere). */
    public static boolean winter(double phase,double offset) {
        return SeasonCoat.inWindow(phase,offset,WINTER_FROM,WINTER_UNTIL);
    }

    /** The individual number, 0 to 1, of an animal: fixed by its UUID. */
    public static double individual(UUID id) {
        return ((id.getLeastSignificantBits()>>>8)&0xFFFF)/65536.0;
    }
    /** The coat shift of an animal, as the rabbit's rule takes it from identity bits. */
    public static double coatOffset(UUID id) {return RabbitCoatRule.offsetOf(id.getLeastSignificantBits());}
    /** Which antler falls first (true: the left): fixed by the UUID. The HALF stage hides this side and keeps the other. */
    public static boolean leftCastFirst(UUID id) {return (id.getMostSignificantBits()&1L)==0;}

    /** How many hard antlers a step from {@code last} to {@code now} casts: what the stag carried that it no longer carries. */
    public static int casts(Stage last,Stage now) {
        return Math.max(0,last.hard()-now.hard());
    }

    /** The saved memory of a stag's last stage, which is what stops a reload from casting twice. The first reading after a birth
     *  or a load with nothing saved only learns the stage and casts nothing. */
    public static final class Tracker {
        private Stage last;
        public Tracker() {}
        public Tracker(Stage last) {this.last=last;}
        /** The stage learned so far, or null before the first reading. */
        public Stage last() {return last;}
        /** The antlers that moving to {@code now} would cast, without moving. */
        public int pending(Stage now) {return last==null?0:casts(last,now);}
        /** Moves to {@code now} and returns the antlers cast by the move. */
        public int step(Stage now) {
            int n=pending(now);
            last=now;
            return n;
        }
        /** The saved form: the stage's ordinal, or -1 before the first reading. */
        public int save() {return last==null?-1:last.ordinal();}
        /** The deer loaded from a save: -1 (or anything out of range) is "nothing saved". */
        public static Tracker load(int saved) {
            var all=Stage.values();
            return new Tracker(saved>=0&&saved<all.length?all[saved]:null);
        }
    }

    private static double clamp01(double v) {return v<0?0:Math.min(v,.999999);}
}
