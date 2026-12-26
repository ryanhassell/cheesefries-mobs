package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** TM-I1. What the giant anteater model needs of one animal this frame: the eased numbers the entity keeps on the client
 *  (rear, rest, sip, swipe, alarm), the server's own phase through a piece of work, and a number of its own. The gait comes
 *  from the walk animation the game already tracks. */
public final class GiantAnteaterRenderState extends LivingEntityRenderState {
    /** 0 to 1, up on its hind legs: the threat. */
    public float rear;
    /** 0 to 1, lying under its tail. */
    public float rest;
    /** 0 to 1, nosing a mound: head and snout down, a fore leg raking, the tongue flicking. */
    public float sip;
    /** 0 to 1, the one swipe of a foreleg that follows a blow. */
    public float swipe;
    /** 0 to 1, wary: the head comes up and the ears go back. */
    public float alarm;
    /** 0 to 1 through the piece of work the server is doing (the sip's flicks are read from it). */
    public float phase;
    /** Progress through a live catch's snout shake, zero when inactive. */
    public float shakePhase;
    /** A number of its own, 0 to 1, from the UUID: puts breathing and the banner's drift out of step with its neighbours'. */
    public float individual;
}
