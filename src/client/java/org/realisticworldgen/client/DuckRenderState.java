package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** R391. What the duck model needs of one bird this frame. */
public final class DuckRenderState extends LivingEntityRenderState {
    /** How far it is tipped up, 0 riding level to 1 upended with the tail straight in the air: the dabble. */
    public float tip;
    /** Downstroke at a worm. Both feet stay planted on the bank. */
    public float peck;
    /** Courtship blend and the pair's shared clock, with a short delay for the answer. */
    public float pump,pumpTime;
    /** How far into flight it is, and the wingbeat's own phase. */
    public float fly,beat;
    /** How far down on its clutch it is sitting. */
    public float brood;
    /** Whether it is sitting in water, which lowers it so it rides with its belly under the surface. */
    public float floating;
    /** A number of its own, 0 to 1, so a raft of them never moves as one body. */
    public float individual;
    /** Whether this bird is a drake; the renderer picks the skin from it. */
    public boolean drake;
    /** R430. The take-off, the climb and the landing, from the synced flight phase. */
    public float launch,climb,land;
}
