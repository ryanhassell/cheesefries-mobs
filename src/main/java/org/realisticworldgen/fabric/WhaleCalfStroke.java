package org.realisticworldgen.fabric;

import java.util.UUID;
import net.minecraft.util.Mth;
import org.realisticworldgen.fabric.WhaleCalfGoal.Swimmer;
import org.realisticworldgen.fabric.mob.SwimMotion;

/** A settled calf takes up the parent's rhythm a few ticks behind.
 * Formation and breathing still own all movement and posture. */
final class WhaleCalfStroke {
    static final int SETTLE=16,DELAY=4;
    private int parent=-1,seen,held;
    private float correction;

    // Server. The existing escort has already checked identity, water and sight.
    void observe(int tick,int id,Swimmer young,Swimmer adult) {
        var axis=adult.forward();
        var gap=adult.feet().subtract(young.feet());
        double across=Math.abs(gap.x*axis.z-gap.z*axis.x);
        if(!young.young()||adult.young()||!young.cruising()||!adult.cruising()
                ||Math.abs(across-WhaleCalfGoal.FLANK)>.7||Math.abs(gap.dot(axis)-WhaleCalfGoal.TRAIL)>1.5
                ||Math.abs(gap.y+.8)>1||young.forward().dot(axis)<.98
                ||Math.abs(young.turn())>.025||Math.abs(adult.turn())>.025
                ||adult.drift().dot(axis)<.06||young.drift().dot(axis)<.05
                ||young.drift().distanceToSqr(adult.drift())>.035*.035) {
            clear();
            return;
        }
        if(parent!=id||tick-seen!=1)held=0;
        parent=id;
        seen=tick;
        held=Math.min(SETTLE,held+1);
    }

    void clear() {parent=-1;held=0;}
    int guide(int tick) {return seen==tick&&held==SETTLE?parent:-1;}

    // Client. WhaleModel adds MobAnimations.individual to the accumulated
    // stroke. Match that visible phase, even for opposite individual seeds.
    private static float seed(UUID id) {
        return (id.getMostSignificantBits()>>>40)/(float)(1<<24)*Mth.TWO_PI;
    }

    void match(SwimMotion calf,UUID young,SwimMotion adult,UUID guide,int lag) {
        // If the adult ticks second its current sample is already a tick old.
        float aim=adult.stroke+seed(guide)-adult.rate(adult.effort)*(DELAY-lag);
        float gap=Mth.wrapDegrees((aim-calf.stroke-seed(young))*Mth.RAD_TO_DEG)*Mth.DEG_TO_RAD;
        adjust(calf,gap*.16F);
    }

    void release(SwimMotion calf) {
        if(correction!=0)adjust(calf,0);
    }

    private void adjust(SwimMotion calf,float change) {
        // Keep both ends of the ordinary interpolation intact. Only nudge
        // the new sample, never rewind the spine or reset a display clock.
        float limit=Math.min(.028F,calf.rate(calf.effort)*.38F);
        // A negative full turn wraps to -0. Keep zero positive so the next Mth.approach has ordered bounds.
        correction=Math.clamp(Mth.approach(correction,change==0F?0F:change,.005F),-limit,limit);
        calf.stroke+=correction;
    }
}
