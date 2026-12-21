package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.Orca;

/** R333. What the orca model needs of one animal this frame. */
public final class OrcaRenderState extends LivingEntityRenderState {
    public Orca.Work work=Orca.Work.CRUISE;
    /** 0 to 1 through whatever it is doing, from the server, so a pod's passes land in turn and not together. */
    public float phase;
    /** How far up at the surface it is, eased. */
    public float up;
    /** Signed, eased look toward the other member of a surface lesson. */
    public float spyhop;
    /** Signed pressure on the left (+) or right (-) paddle. */
    public float kelpBrush;
    /** Signed bank in the underwater mother and calf exchange. */
    public float familyRoll;
    /** Signed attention to a mother's passing silhouette at a baitball. */
    public float watch;
    /** Pressure against the bed during a low glide. */
    public float gravelRub;
    /** Effective clearance in world blocks across the posed jaw, fins and body. */
    public float floorDistance=Float.POSITIVE_INFINITY;
    /** How far into a pass at a baitball, and how hard it is pressing something larger than itself. */
    public float pass,press;
    /** R432. Eased on the entity: dashing (a pass, the run at a floe), the plunge under a floe, and circling a ball. */
    public float dash,plunge,ball;
    /** R432. How it is really moving (see {@link org.realisticworldgen.fabric.mob.SwimMotion}): the tail stroke's own
     *  phase in radians, the effort 0 to 1, the turn -1 to 1 (positive to its right) and its pitch in radians, nose down
     *  positive. */
    public float stroke,effort,turn,pitch;
    /** A number of its own, 0 to 1, so a pod does not beat as one body. */
    public float individual;
    /** Hand-posed frames have no transition history and use their work's endpoint. */
    public float formation=-1;

    void swim(float stroke,float individual,float formation) {
        this.individual=individual;
        this.formation=formation;
        // The model expects LINE strokes in pod space. Keep the visible phase
        // continuous even if a work update arrives between animation ticks.
        this.stroke=work==Orca.Work.LINE?stroke+individual*net.minecraft.util.Mth.TWO_PI:stroke;
    }
}
