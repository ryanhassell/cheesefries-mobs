package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** R321, FR-B1. What the dung beetle model needs of one beetle this frame. The beetle ALWAYS has its ball (the dung block
 *  and the cut and bury work are gone), so there is no "has a ball" state: only how far into the roll it is and how far
 *  the ball has turned. */
public final class DungBeetleRenderState extends LivingEntityRenderState {
    /** A number of its own, 0 to 1, that puts this beetle's breath, antennae and leg beat out of step with its
     *  neighbours'. */
    public float individual;
    /** How big this beetle is, 1 being the ordinary one. */
    public float size=1;
    /** The ball is drawn in EVERY state: always 1 (FR-B1). */
    public float ball=1;
    /** How far into the rolling pose, 0 to 1: backward, nose down, front two pairs on the ground, hind pair up on the
     *  ball, the ball ahead. At 0 the beetle rests beside its ball. */
    public float rolling;
    /** How far the ball has turned, in radians, accumulated from the distance the animal has actually TRAVELLED. A
     *  ball that turned on the clock would read as a wheel spinning on ice. */
    public float spin;
}
