package org.realisticworldgen.fabric.fauna;

/** SMALL FAUNA SF-29. The client's strike counter of the flounder, pure so a test reads it without bootstrapping the game
 *  (loading {@link Flounder} itself needs the registries). The ambush goal runs on the server only; its one bit is synced
 *  ({@code Flounder.STRIKING}) and the client plays the strike animation from the rising edge of that bit. */
public final class FlounderStrike {
    private FlounderStrike() {}
    /** Ticks the strike animation runs from the moment the ambush starts: cock up, lunge, fall flat. */
    public static final int TICKS=20;

    /** The counter after one tick: a strike starts on the rising edge of the synced flag, runs {@link #TICKS} ticks whatever
     *  the flag does meanwhile, then rests until the next rising edge. */
    public static int next(int ticks,boolean rising) {
        if(ticks>0) return ticks>=TICKS?0:ticks+1;
        return rising?1:0;
    }
    /** The render contract's {@code strike} for a counter: 0 at rest, then {@code ticks / TICKS} (1 on the last tick). */
    public static float of(int ticks) {return ticks<=0?0F:Math.min(1F,ticks/(float)TICKS);}
}
