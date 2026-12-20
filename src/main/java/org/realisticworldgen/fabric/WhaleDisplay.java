package org.realisticworldgen.fabric;

import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.Whale.Work;

/** Client animation clock. The new activity owns its phase immediately.
 * A cancelled display keeps only the pose it reached, never its timer. */
public final class WhaleDisplay {
    public static final int SETTLE=16;
    public record Release(Work work,float phase,float weight) {
        public static final Release NONE=new Release(Work.CRUISE,0,0);
        public float amount(Work action) {return action==work?weight:0;}
    }

    private Work current;
    private float previous,phase,roll;
    private Release held=Release.NONE;
    private int age;

    private Release snapshot() {
        if(current!=Work.BREACH&&current!=Work.ROLL) return Release.NONE;
        return new Release(current,phase,current==Work.ROLL?roll:1);
    }

    public void tick(Work next,float progress,float bank) {
        if(current!=next&&(current==Work.ROLL||current==Work.BREACH)) {
            held=snapshot();
            age=0;
        } else if(held!=Release.NONE&&++age>=SETTLE) held=Release.NONE;
        previous=current==next?phase:progress;
        phase=progress;
        roll=bank;
        current=next;
    }

    public float phase(Work work,float progress,float partial) {
        return current==work?Mth.lerp(partial,previous,phase):progress;
    }

    public Release release(Work work,float partial) {
        // A network update can be visible before the next animation tick.
        if(work!=current&&(current==Work.ROLL||current==Work.BREACH)) return snapshot();
        if(held==Release.NONE||work==held.work()) return Release.NONE;
        float t=Math.clamp((age+partial)/SETTLE,0,1);
        float remaining=(1-t)*(1-t)*(1+2*t);
        return new Release(held.work(),held.phase(),held.weight()*remaining);
    }
}
