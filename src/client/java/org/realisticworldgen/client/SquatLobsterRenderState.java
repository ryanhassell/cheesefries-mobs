package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** VU-F1. What the squat lobster model needs of one animal this frame. Every scalar is the value the entity would have
 *  eased to; the studio sets them outright. The crawl is the game's own walk position and speed, nothing else. */
public final class SquatLobsterRenderState extends LivingEntityRenderState {
    /** 0..1 how far the colony's freeze is held: claws folded across the face, the body low, nothing moves but the breath. */
    public float freeze;
    /** 0..1 through ONE scatter flick: the tail snaps open and under, the body hops clear, the claws are thrown forward. */
    public float scatter;
    /** A number of its own, 0 to 1 (from the UUID), that puts its antennae, its claws and its step out of step with the next. */
    public float individual;
    /** The ordinal of {@code SquatLobsterVariant}: 0 ivory, 1 pearl, 2 banded. Chooses the skin, never the geometry. */
    public int variant;
}
