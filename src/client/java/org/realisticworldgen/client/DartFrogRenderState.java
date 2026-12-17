package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SMALL FAUNA 2.30 (SF2-36 look B, installed by SF2-60). What one dart frog needs of the entity this frame; the studio sets every
 *  scalar outright, the entity would ease to them. The MORPH is the skin, never the geometry, but it is carried here so the renderer
 *  picks the skin from the state alone. */
public final class DartFrogRenderState extends LivingEntityRenderState {
    /** 0..1 how far through a hop it is (0 = sitting). Crouch, launch, flight, landing in that order. */
    public float hop;
    /** 0..1 the throat pulse of the call; it beats several times a second. */
    public float call;
    /** 0..1 how far it is in the calling posture (head up, chest up). */
    public float callHold;
    /** 0..1 the tongue flick at the litter: out, then back. */
    public float tongue;
    /** 0..3 tadpoles on its back (painted dark decals). */
    public int tadpoles;
    /** 0 to 1 from the UUID: puts its glances, its breath and its fidgets out of step with the next frog. */
    public float individual;
    /** 0..4, the morph ({@code DartFrog.Variant}): strawberry, azureus, golden, green_black, yellow_banded. */
    public int variant;
}
