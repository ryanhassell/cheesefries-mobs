package org.realisticworldgen.fabric.mob;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;

/** BIG FAUNA BF-G1 (2.8). THE WIND-UP EVERY ATTACK PASSES. A dangerous animal never strikes out of nothing: it first shows
 *  a tell (an ambusher sinks to eyes-only and hisses, a mother lays her ears back, a bull spreads its ears), and
 *  the strike is refused until the tell has run for at least {@link #MIN} ticks. The same countdown is synced to the client,
 *  so the model holds its tell pose for exactly as long as the behaviour does.
 *
 *  <p>The state is one counter: 0 when there is no tell, otherwise {@code 1 +} the ticks the tell has run. That one number is
 *  the synced "flag and countdown": the animal keeps an {@code EntityDataAccessor<Integer>}, writes {@link #sync()} into it
 *  each tick the tell changes ({@link #write}), and the render state reads {@link #winding(int)} and {@link #progress(int,int)}
 *  off it. Pure on the numbers; nothing here touches a level. Generic: no animal is named. */
public final class Tell {
    /** The least wind-up any attack of the mod may have, in ticks (half a second). */
    public static final int MIN=10;
    /** The wind-up the dangerous animals use (a second). */
    public static final int STANDARD=20;

    private final int required;
    private boolean winding;
    private int ticks;

    /** A tell that must run {@code required} ticks before a strike; refuses fewer than {@link #MIN}. */
    public Tell(int required) {
        if(required<MIN) throw new IllegalArgumentException("a tell of "+required+" ticks is under the "+MIN+" minimum");
        this.required=required;
    }

    public int required() {return required;}
    /** Whether a tell is running. */
    public boolean winding() {return winding;}
    /** Ticks the running tell has shown (0 when none, or on the tick it began). */
    public int ticks() {return winding?ticks:0;}
    /** Ticks still to wait before a strike is allowed (0 when ready; {@link #required} when none is running). */
    public int remaining() {return winding?Math.max(0,required-ticks):required;}
    /** Whether the tell has run long enough for a strike. */
    public boolean ready() {return winding&&ticks>=required;}

    /** Starts the tell (a tell already running goes on). */
    public void begin() {
        if(winding) return;
        winding=true;ticks=0;
    }
    /** Counts one tick of a running tell. Call once per tick from the attack goal. */
    public void tick() {
        if(winding&&ticks<Integer.MAX_VALUE) ticks++;
    }
    /** Drops the tell (the target left, the animal was hurt into another state, a Peaceful difficulty). */
    public void cancel() {winding=false;ticks=0;}

    /** The strike: true, and the tell is over, only when the tell is {@link #ready}; otherwise false and nothing changes
     *  (the goal keeps winding, or gives up). EVERY attack of a BF or MF animal goes through here. */
    public boolean strike() {
        if(!ready()) return false;
        cancel();
        return true;
    }

    // ---------------------------------------------------------------- the synced number

    /** The number to write into the animal's synced data: 0 when no tell runs, otherwise {@code 1 + ticks}. */
    public int sync() {return winding?1+ticks:0;}
    /** Whether a synced value says a tell is running. */
    public static boolean winding(int synced) {return synced>0;}
    /** Ticks a synced value says the tell has shown. */
    public static int ticks(int synced) {return Math.max(0,synced-1);}
    /** How far a synced tell is, 0 to 1, against the wind-up the animal declares (the render state's pose blend). */
    public static float progress(int synced,int required) {
        if(synced<=0||required<=0) return 0;
        return Math.min(1F,ticks(synced)/(float)required);
    }
    /** Writes this tell into the animal's synced data when it has changed. Call each tick. */
    public void write(SynchedEntityData data,EntityDataAccessor<Integer> accessor) {
        int now=sync();
        if(data.get(accessor)!=now) data.set(accessor,now);
    }
}
