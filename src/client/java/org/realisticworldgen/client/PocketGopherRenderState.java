package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** PROSPECTING FAUNA 2 (PF-D2c). What the pocket gopher model needs of one gopher this frame (the studio sets every scalar outright). */
public final class PocketGopherRenderState extends LivingEntityRenderState {
    /** 0 hidden in the plug, 1 out and at its peek. */
    public float surface=1F;
    /** 0..1: round once per push of spoil. */
    public float push;
    /** 0..1: the scoot back. */
    public float retreat;
    /** 0..1, its own number from the UUID. */
    public float individual;
}
