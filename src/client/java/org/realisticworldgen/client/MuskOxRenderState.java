package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** R298. What the musk ox model needs of one animal this frame. */
public final class MuskOxRenderState extends LivingEntityRenderState {
    /** How far the ring is closed, 0 grazing to 1 squared up with the head down and the horns out. Everything about a
     *  musk ox under threat is on this one number: the head drops, the feet plant, the skirt stops swinging and the
     *  whole animal starts to tremble. */
    public float ring;
    /** How far the head is down in the forage, 0 to 1. Deeper than the ring, and never at the same time as it. */
    public float graze;
    public float browse;
    /** Only an outgoing bite or lick can still contribute when defense takes over. */
    public boolean releasing;
    /** Dip toward exposed halite (0) or a thin dry pile (1). */
    public float lick;
    public int saltLayers;
    /** How far it is into a charge: the one thing a musk ox does fast. */
    public float charge;
    /** A number of its own, 0 to 1, so a herd of them never breathes as one body. */
    public float individual;
}
