package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** R293. What the giant isopod model needs of one isopod this frame. The gait comes from the walk animation the game
 *  already tracks; the other two are the animal's only moods -- shut, and stooped over something dead. */
public final class GiantIsopodRenderState extends LivingEntityRenderState {
    /** A number of its own, 0 to 1, that puts this one's breath, antennae and plate flex out of step with the others'
     *  at the same whale fall. */
    public float individual;
    /** How far into the curl, 0 flat on its feet to 1 a closed ball. */
    public float curled;
    /** How far into feeding at a body, 0 walking to 1 head down over it. */
    public float gather;
    /** Reach over a submerged ledge, independently for the two feelers. */
    public float probeRight,probeLeft;
}
