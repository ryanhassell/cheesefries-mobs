package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** R212. What the jellyfish model needs of one upside-down jellyfish this frame. */
public final class UpsideDownJellyfishRenderState extends LivingEntityRenderState {
    /** Where its pulse is, 0 to 1 round a cycle (it may read a little under 0 just after a cycle turns). */
    public float pulse;
    /** How far it is into drifting rather than lying on the bed, 0 to 1: eased over about a second either way, so an animal
     *  lifting off swells into its harder pulse instead of snapping into it. */
    public float flight;
    /** Degree of folding in dim water, from open to tucked. */
    public float rest;
    /** A number of its own, 0 to 1, that turns its arms' sway out of step with its neighbours'. */
    public float individual;
}
