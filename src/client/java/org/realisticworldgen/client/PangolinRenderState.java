package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** R318. What the pangolin model needs of one animal this frame. The gait comes from the walk animation the game
 *  already tracks. The remaining poses follow the animal's synced activity and mood. */
public final class PangolinRenderState extends LivingEntityRenderState {
    /** A number of its own, 0 to 1, that puts this animal's breathing, ears, snout and scale ripple out of step with
     *  its neighbours'. */
    public float individual;
    /** How far into the ball it is, 0 walking to 1 shut: the hips roll forward, the chest tucks under, the tail comes
     *  over the top and the scales stand out. */
    public float curled;
    /** How far into a piece of work, 0 to 1: the front claws at a mound's flank or in the ground, the snout driven
     *  forward, the back legs braced. */
    public float work;
    /** Relaxed sleep, distinct from the armoured ball. */
    public float sleep;
    /** How alarmed it is, 0 calm to 1: the ears go back and the head comes down before the ball does. */
    public float alarm;
}
