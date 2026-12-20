package org.realisticworldgen.fabric.mob;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/** R432. What a swimmer's model needs to know about how the animal is actually MOVING, kept on the client a tick at a
 *  time: how hard it is turning, how hard it is working, where its tail stroke is, and which way its nose points.
 *
 *  Reported from play: "animations for whales and orcas suck". Both models were driven by a clock and a work flag and
 *  nothing else, so a whale beat its tail at one rate whether it was idling or crossing an ocean, went round a corner
 *  as a rigid plank, and dived with its body held level while the entity underneath it dropped away -- the entity's
 *  own pitch, which {@link SwimControl} turns toward where it is going, was never drawn. This is those four things,
 *  measured from the entity rather than invented by the model:
 *  <ul>
 *  <li>{@link #turn}: the yaw it is actually turning at, as a share of its hardest turn, positive to its right, eased so
 *      a bank comes on and goes off rather than snapping;</li>
 *  <li>{@link #effort}: how fast it is actually going, as a share of its working speed;</li>
 *  <li>{@link #stroke}: the tail stroke's phase, ACCUMULATED a tick at a time at a rate the effort sets. A beat written
 *      as {@code sin(age * rate)} jumps whenever the rate changes, because the whole age is multiplied by the new rate
 *      at once; a phase that is added to only ever moves forward at the rate of the moment, so a whale that speeds up
 *      beats faster from where its tail already is;</li>
 *  <li>{@link #pitch}: the entity's own pitch in radians, positive nose DOWN, eased.</li>
 *  </ul>
 *  One object per animal, ticked from the animal's client tick; nothing on the server. */
public final class SwimMotion {
    /** The yaw, in degrees a tick, that counts as the hardest turn; the speed, in blocks a tick, that counts as full
     *  effort; and the tail's rate, in radians a tick, at rest and at full effort. */
    private final float hardestTurn,working,restRate,fullRate;
    public float turn,turnO,effort,effortO,stroke,strokeO,pitch,pitchO;

    public SwimMotion(float hardestTurn,float working,float restRate,float fullRate) {
        this.hardestTurn=hardestTurn;this.working=working;this.restRate=restRate;this.fullRate=fullRate;
    }

    /** One client tick. */
    public void tick(Entity animal) {
        turnO=turn;effortO=effort;strokeO=stroke;pitchO=pitch;
        float yaw=Mth.wrapDegrees(animal.getYRot()-animal.yRotO);
        turn+=Math.clamp(Math.clamp(yaw/hardestTurn,-1,1)-turn,-.06F,.06F);
        double dx=animal.getX()-animal.xo,dy=animal.getY()-animal.yo,dz=animal.getZ()-animal.zo;
        float going=(float)Math.min(1,Math.sqrt(dx*dx+dy*dy+dz*dz)/working);
        // Up to speed a little faster than it comes off it: a stroke starts the moment it is wanted, and a big animal
        // coasts.
        effort+=Math.clamp(going-effort,-.02F,.04F);
        stroke+=restRate+(fullRate-restRate)*effort;
        // Kept small, and both ends moved together so the eased value never sees the wrap.
        if(stroke>1000) {stroke-=Mth.TWO_PI*150;strokeO-=Mth.TWO_PI*150;}
        pitch+=Math.clamp(animal.getXRot()*Mth.DEG_TO_RAD-pitch,-.04F,.04F);
    }

    /** Draws the stroke toward a phase the caller shares with others -- a pod coming in abreast beats as one -- at
     *  most this many radians a tick, so it slides into step rather than jumping. */
    public void pull(float shared,float most) {
        float gap=Mth.wrapDegrees((shared-stroke)*Mth.RAD_TO_DEG)*Mth.DEG_TO_RAD;
        stroke+=Math.clamp(gap,-most,most);
    }

    public float turn(float partial) {return Mth.lerp(partial,turnO,turn);}
    public float effort(float partial) {return Mth.lerp(partial,effortO,effort);}
    public float stroke(float partial) {return Mth.lerp(partial,strokeO,stroke);}
    public float pitch(float partial) {return Mth.lerp(partial,pitchO,pitch);}
    /** The tail's rate at an effort, for anything that has to reproduce the stroke without ticking it: the studio. */
    public float rate(float effort) {return restRate+(fullRate-restRate)*effort;}
}
