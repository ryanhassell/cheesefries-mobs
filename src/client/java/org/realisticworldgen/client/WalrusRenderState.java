package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.Walrus;

/** R363. What the walrus model needs of one animal this frame. */
public final class WalrusRenderState extends LivingEntityRenderState {
    /** What it is doing, which decides the pose; the eased numbers below decide how far into it. */
    public Walrus.Work work=Walrus.Work.SWIM;
    /** 0 to 1 through whatever that is, taken from the server so a heave lands on the same tick on both sides. */
    public float phase;
    public float dive,root,threat;
    public boolean bull;
    /** A second upper canine behind each front tooth. Calves show both pairs emerging. */
    public boolean pairedExtraTusks;
    /** How far it is out of the water and settled, eased over about a second: coming ashore is a haul, not a snap. */
    public float hauled;
    /** How far it is into one heave of the tusks, 1 at the moment the front end goes up. */
    public float lever;
    /** How hard it is shoving its neighbour, which is the argument a heap is made of. */
    public float shove;
    /** How far into a bellow: neck up, throat swelling. */
    public float bellow;
    /** How far into a spar with another bull: reared on the fore flippers, jabbing down. */
    public float spar;
    /** Whether it is lying packed against another animal, which tips it over onto its neighbour. */
    public boolean heaped;
    /** Negative for hand-posed states that supply only the heap flag. */
    public float heapLean=-1;
    /** Signed ease toward a resting calf or its mother. */
    public float shelter;
    /** Dozing, 0 to 1, when something outside the model decides it (the studio); below 0 the model reads its own slow
     *  clock, so a heap of them nods off and wakes one at a time. */
    public float doze=-1;
    /** A number of its own, 0 to 1, so a beach of forty of them does not breathe as one body. */
    public float individual;
}
