package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SMALL FAUNA 2.19 (SF-28). What the painted turtle model needs of one turtle this frame: the render contract of
 *  {@code PaintedTurtle}. The walk is vanilla's {@code walkAnimationPos} and {@code walkAnimationSpeed}. */
public final class PaintedTurtleRenderState extends LivingEntityRenderState {
    /** 0..1 how far it is basking: legs out, neck long, belly down. */
    public float bask;
    /** 0..1 through the slide off a log into the water. */
    public float slide;
    /** 0..1 swimming (eased in and out of the water). */
    public float swim;
    /** 0..1 the neck stretched (1 basking, .5 foraging); a little more neck on top of whatever the pose gives. */
    public float neck;
    /** Signed pull at a submerged tuft. Zero for all surface feeding. */
    public float tug;
    /** A number of its own, 0 to 1 (from the UUID). */
    public float individual;
}
