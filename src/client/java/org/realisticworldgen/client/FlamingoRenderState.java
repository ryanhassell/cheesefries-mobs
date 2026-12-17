package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SF2-58. What the flamingo model needs of one bird this frame (the render contract of design 2.26, plus the shared bird contract). */
public final class FlamingoRenderState extends LivingEntityRenderState {
    /** Head down and inverted, bill sweeping (0 to 1). */
    public float feed;
    /** One leg drawn up under the belly (0 to 1). */
    public float oneLeg;
    /** Neck coiled and the head laid on the back (0 to 1). */
    public float tuck;
    /** The neck drawn up straight and the head flagging side to side, as in the flock march (0 to 1). */
    public float flagging;
    /** Through a running take-off, 0 to 1: the run across the water, then the legs leaving it. */
    public float run;
    /** In the air (0 to 1), and the wingbeat's own phase. */
    public float fly,beat;
    /** The loop's phase, 0 to 1, for the motions that belong to a cycle (the sweep, the flag). */
    public float cycle;
    /** A chick (0 or 1): a bigger head, small wings, a bill hardly bent. */
    public float chick;
    /** James's flamingo (the paler kind of the salars), not the lesser. */
    public boolean james;
    /** A number of its own, 0 to 1, so a flock never shifts as one body. */
    public float individual;
}
