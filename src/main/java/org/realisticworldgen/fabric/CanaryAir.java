package org.realisticworldgen.fabric;

import net.minecraft.util.StringRepresentable;
import org.realisticworldgen.planet.VolcanicGas;

import java.util.function.DoubleUnaryOperator;

public final class CanaryAir {
    private CanaryAir() {}

    /** One air read (two probes) per this many ticks per player holding a cage, however many cages. The program's one per-second exception. */
    public static final int EVERY=20;
    /** Probes in one read: the feet and the eyes. */
    public static final int PROBES=2;
    /** Eyes under a limnic surface this long is DOWN (proposal). */
    public static final int LIMNIC_DOWN=100;
    /** Clean air this long stands a DOWN bird up again. */
    public static final int RECOVER=200;

    public enum State implements StringRepresentable {
        SINGING("singing"),SILENT("silent"),DROOPED("drooped"),DOWN("down");
        private final String id;
        State(String id) {this.id=id;}
        @Override public String getSerializedName() {return id;}
        public State worse(State other) {return other.ordinal()>ordinal()?other:this;}
    }

    /** What one read saw: the volcanic concentration at the feet and at the eyes, and the limnic surface against both. */
    public record Reading(double feet,double eyes,boolean feetUnder,boolean eyesUnder) {
        public static final Reading CLEAN=new Reading(0,0,false,false);
    }

    /** Whether this player's read is due this tick: a fixed offset by entity id so the players spread over the second. */
    public static boolean due(long tick,int playerId) {return Math.floorMod(tick+playerId,(long)EVERY)==0;}

    /** The one read: exactly {@link #PROBES} calls of {@code concentrationAtY}, the feet then the eyes. {@code surface} is the limnic
     *  surface height of the column, or negative infinity where there is none. */
    public static Reading read(double feetY,double eyeY,DoubleUnaryOperator concentrationAtY,double surface) {
        double feet=concentrationAtY.applyAsDouble(feetY);
        double eyes=concentrationAtY.applyAsDouble(eyeY);
        return new Reading(feet,eyes,feetY<surface,eyeY<surface);
    }

    /** The volcanic column of the table. */
    public static State volcanic(double feet,double eyes) {
        if(eyes>=GasSnuff.THRESHOLD) return State.DOWN;
        if(eyes>=VolcanicGas.HARM) return State.DROOPED;
        if(feet>0) return State.SILENT;
        return State.SINGING;
    }
    /** The limnic column of the table; {@code eyesUnderTicks} is how long the eyes have been under. */
    public static State limnic(boolean feetUnder,boolean eyesUnder,int eyesUnderTicks) {
        if(eyesUnder) return eyesUnderTicks>=LIMNIC_DOWN?State.DOWN:State.DROOPED;
        if(feetUnder) return State.SILENT;
        return State.SINGING;
    }
    /** The worse of the two columns. A function of the probe values and the booleans only. */
    public static State of(double feet,double eyes,boolean feetUnder,boolean eyesUnder,int eyesUnderTicks) {
        return volcanic(feet,eyes).worse(limnic(feetUnder,eyesUnder,eyesUnderTicks));
    }

    /** One player's bird over time: how long the eyes have been under, and the clean air that stands a DOWN bird up. */
    public static final class Tracker {
        private State shown;
        private int under,clean;

        public Tracker() {this(State.SINGING,0);}

        /** A saved DOWN bird still needs a full interval of observed clean air.
         *  Time under the surface follows the carrier, recovery follows the bird. */
        Tracker(State saved,int under) {
            this.shown=saved;
            this.under=under;
        }

        public State shown() {return shown;}
        public int under() {return under;}
        public int clean() {return clean;}

        /** Takes one read that stands for {@code ticks} ticks and returns the state the cage shows. */
        public State step(Reading r,int ticks) {
            under=r.eyesUnder()?under+ticks:0;
            State raw=of(r.feet(),r.eyes(),r.feetUnder(),r.eyesUnder(),under);
            if(raw==State.DOWN) {clean=0;return shown=State.DOWN;}
            if(shown==State.DOWN) {
                clean=raw==State.SINGING?clean+ticks:0;
                if(clean<RECOVER) return State.DOWN;
            }
            clean=0;
            return shown=raw;
        }
        public State step(Reading r) {return step(r,EVERY);}
    }
}
