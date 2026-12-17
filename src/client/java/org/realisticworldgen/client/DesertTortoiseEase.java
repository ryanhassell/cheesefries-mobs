package org.realisticworldgen.client;

import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.fauna.DesertTortoise;

/** MF-I7. The desert tortoise's EASED channels (design/more-fauna/desert_tortoise.md 9, Must 5): the entity's state and its
 *  {@code withdrawn} flag are switches, so the renderer eases them into the 0 to 1 channels the model reads.
 *
 *  <p>The three SHUT channels are separate and DELAYED, because a tortoise does not shut all at once: the head goes first, the
 *  forelegs {@link #DELAY} ticks later, the hind legs later still, and coming out they unfold in the same order, so the head always
 *  LEADS the legs (by 3 ticks of an 18-tick unfold, .17 of it: Must 5 asks .1 to .25). Pure: no entity, no level, steppable in a test. */
public final class DesertTortoiseEase {
    public static final int HEAD=0,FORE=1,HIND=2,DIG=3,GRAZE=4,BURROW=5,BRUMATE=6,SWIM=7,CHANNELS=8;
    /** Ticks a channel waits after its target changes before it starts to move (head, forelegs, hind legs lag in that order). */
    public static final float[] DELAY={0,3,6,0,0,0,0,0};
    /** Ticks a channel takes to travel 0 to 1 once it moves. */
    public static final float[] TICKS={12,12,12,10,8,16,30,10};

    private final float[] value=new float[CHANNELS],wait=new float[CHANNELS];
    private final boolean[] target=new boolean[CHANNELS];

    /** The channel's value, 0 to 1. */
    public float get(int channel) {return value[channel];}

    /** Jumps every channel to its target (a tortoise that has just come into view is not mid-move). */
    public void snap(boolean[] want) {
        for(int i=0;i<CHANNELS;i++) {target[i]=want[i];value[i]=want[i]?1F:0F;wait[i]=0;}
    }

    /** Advances {@code dt} ticks toward {@code want} (one flag per channel). */
    public void step(boolean[] want,float dt) {
        for(int i=0;i<CHANNELS;i++) {
            if(want[i]!=target[i]) {target[i]=want[i];wait[i]=DELAY[i];}
            float left=dt;
            if(wait[i]>0) {float w=Math.min(wait[i],left);wait[i]-=w;left-=w;}
            float goal=target[i]?1F:0F;
            value[i]=Mth.clamp(value[i]+Math.signum(goal-value[i])*left/TICKS[i],0F,1F);
            if(Math.abs(goal-value[i])<1e-4F) value[i]=goal;
        }
    }

    /** Which channels the contract asks for: the withdrawn flag or state shuts the three; BRUMATE is its own deep sleep. */
    public static boolean[] want(DesertTortoise.State state,boolean withdrawn) {
        var w=new boolean[CHANNELS];
        boolean shut=withdrawn||state==DesertTortoise.State.WITHDRAW;
        w[HEAD]=w[FORE]=w[HIND]=shut;
        w[DIG]=!shut&&state==DesertTortoise.State.DIG;
        w[GRAZE]=!shut&&state==DesertTortoise.State.GRAZE;
        w[BURROW]=!shut&&state==DesertTortoise.State.BURROW_REST;
        w[BRUMATE]=!shut&&state==DesertTortoise.State.BRUMATE;
        w[SWIM]=!shut&&state==DesertTortoise.State.SWIM;
        return w;
    }

    /** Copies the channels into a render state. */
    public void into(DesertTortoiseRenderState s) {
        s.shut=value[HEAD];s.shutFore=value[FORE];s.shutHind=value[HIND];
        s.dig=value[DIG];s.graze=value[GRAZE];s.burrow=value[BURROW];s.brumate=value[BRUMATE];s.swim=value[SWIM];
    }
}
