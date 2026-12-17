package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** R348. What the flying fish model needs of one fish this frame. */
public final class FlyingFishRenderState extends LivingEntityRenderState {
    /** How far it is into the glide, 0 swimming to 1 in the air, eased over about a third of a second either way. */
    public float glide;
    /** How far it is into a scull, 0 to 1: the lower lobe of the tail dipped and beating. */
    public float scull;
    /** How far it is into flopping where it landed, 0 to 1, which rolls it onto its side. */
    public float flop;
    /** A number of its own, 0 to 1, that puts its beat and its wings out of phase with the rest of the school. */
    public float individual;
}
