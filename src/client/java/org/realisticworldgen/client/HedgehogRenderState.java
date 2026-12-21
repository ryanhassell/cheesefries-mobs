package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SMALL FAUNA 2.3 and 2.5 (SF2-50, the install of SF2-11). What the hedgehog model needs of one hedgehog this frame: every scalar is
 *  the value the entity would have eased to, and the studio sets them outright. */
public final class HedgehogRenderState extends LivingEntityRenderState {
    /** Resting on the owner's shoulder, with feet tucked. */
    public boolean onShoulder;
    /** 0..1 how far it has rolled up: head and legs tucked inside the spines, the spines raised. */
    public float ball;
    /** 0..1 how far the nose is pushed out of the ball to look (the PEEK, at ball .7). */
    public float peek;
    /** 0..1 how far the nose is down: the snuffle. */
    public float snout;
    /** Elapsed ticks of the recoil after a garden snail shuts, zero at rest. */
    public float shellTime;
    /** Elapsed ticks since a footfall close to the raised quills. */
    public float bristleTime;
    /** A number of its own, 0 to 1 (from the UUID), that puts its nose sweep and its step out of step with the next. */
    public float individual;
}
