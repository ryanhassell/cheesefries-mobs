package org.realisticworldgen.client;

import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.fauna.ReefShark;

/** MORE FAUNA MF-I13. One reef shark's swim on the client, ticked once a game tick and read every frame: how much of each {@link ReefShark.Act}
 *  is in the pose, the tail beat's eased rate and the stroke's phase. Pure (no entity, no level), so the tests drive it.
 *
 *  <ul>
 *  <li>{@link #weight}: eased toward the one-hot of the act at {@code 1 / EASE_TICKS} a tick (A7: a blend takes at least five ticks), so a change of
 *      act never snaps. The lunge alone ramps over {@code LUNGE_TICKS}: it lasts six ticks and the server syncs the act only every five, so a
 *      five-tick ramp would never show the jaw (reported: the one blend under five ticks).</li>
 *  <li>{@link #beat}: the synced tail-beat rate (0 to 1; never 0), eased so a change of act changes the rate over several ticks.</li>
 *  <li>{@link #stroke}: the wave's phase, ACCUMULATED a tick at a time at {@link #rate}, so a shark that quickens beats faster from where its tail
 *      already is (a beat written as sin(age * rate) jumps whenever the rate changes). It never stops: even a glide beats (a shark must keep
 *      swimming to breathe).</li>
 *  </ul> */
public final class ReefSharkMotion {
    public static final float EASE_TICKS=5F,LUNGE_TICKS=3F;
    /** The stroke's rate in radians a tick at a beat of 0 and the extra at a beat of 1: a glide beats once in about 35 ticks, a cruise once in 23, a bolt once in 15. */
    public static final float RATE_REST=.12F,RATE_GAIN=.30F;

    public final float[] weight=new float[ReefShark.Act.values().length];
    public float beat=.5F,stroke,strokeO;
    private boolean started;
    public int lastTick=Integer.MIN_VALUE;

    /** The stroke's rate in radians a tick at this beat. */
    public static float rate(float beat) {return RATE_REST+RATE_GAIN*Math.clamp(beat,0F,1F);}

    /** One game tick toward this act at this synced beat. */
    public void tick(ReefShark.Act act,float beatTarget) {
        if(!started) {
            started=true;
            weight[act.ordinal()]=1F;
            beat=beatTarget;
        }
        strokeO=stroke;
        for(int i=0;i<weight.length;i++) {
            float target=i==act.ordinal()?1F:0F;
            float ease=(i==ReefShark.Act.STRIKE.ordinal()&&target>weight[i])?LUNGE_TICKS:EASE_TICKS;
            weight[i]+=(target-weight[i])*Math.clamp(1F/ease,0F,1F);
        }
        beat+=(beatTarget-beat)*.2F;
        stroke+=rate(beat);
        if(stroke>1000F) {stroke-=Mth.TWO_PI*150F;strokeO-=Mth.TWO_PI*150F;}
    }
    public float stroke(float partial) {return Mth.lerp(partial,strokeO,stroke);}
}
