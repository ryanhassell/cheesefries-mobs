package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** PF-W1I. What the dipper model needs of one bird this frame. */
public final class DipperRenderState extends LivingEntityRenderState {
    /** How far it is aloft, 0 perched to 1 flying. */
    public float fly;
    /** How far it is under the water walking the bed, 0 above to 1 on the bed. */
    public float under;
    /** Bill reaching for the bed at a claimed forage spot. */
    public float probe;
    /** Progress through a bob, 0..1, or -1 when it is not bobbing. */
    public float bob=-1;
    /** Progress through the song, 0..1, or -1 when it is not singing. */
    public float sing=-1;
    /** How hard it walks (0..1), for the feet on a bank or the bed. */
    public float moving;
    /** The wingbeat cycle in the air, 0..1. */
    public float beat;
    /** A nestling, and how hard it begs. */
    public float chick,beg;
    /** A number of its own, 0..1, so two birds on one riffle never move alike. */
    public float individual;
}
