package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SMALL FAUNA 2.6 (SF2-50, the install of SF2-12). What the mole model needs of one mole this frame; the studio sets every scalar
 *  outright, the entity would ease to them. */
public final class MoleRenderState extends LivingEntityRenderState {
    /** 0..1 round the paddle cycle. */
    public float phase;
    /** 0 standing, 1 shuffling. */
    public float move;
    /** 0..1 head up and sampling the air. */
    public float sniff;
    /** 0..1 how far into digging in (20 ticks). */
    public float dig;
    /** 0..1 popping out of the hill; 1 = fully out and at rest. */
    public float surface=1F;
    /** 0..1, its own number from the UUID. */
    public float individual;
}
