package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SF2-53. What the burrowing owl model needs of one bird this frame (the render contract of design 2.11, plus the shared bird contract). */
public final class BurrowingOwlRenderState extends LivingEntityRenderState {
    // Travel and hover repeat together every 50 ticks (18 and 39 beats).
    // Reduce before adding the frame fraction, while the tick count is still exact.
    float wingTicks=-1;
    void wingClock(int tickCount,float partialTicks) {
        wingTicks=Integer.remainderUnsigned(tickCount,50)+partialTicks;
    }

    /** How far it is aloft, 0 standing to 1 flying. */
    public float fly;
    /** How far it is in a hover over its prey, 0..1. */
    public float hover;
    /** The drop on the prey, 0..1: the ease-in the entity sends (0 when it is not dropping). */
    public float drop;
    /** The deep head-bob act, 0..1 (0 when it is not bobbing). */
    public float bob;
    /** A ground peck, 0..1 (0 when it is not pecking). */
    public float peck;
    /** The coo: 0..1 over one call (0 when it is not calling). */
    public float call;
    /** A preen bout, 0..1, or -1 when it is not preening. */
    public float preen=-1;
    /** Time through a grounded dust bath, zero outside it. */
    public float dust;
    /** Crouching (an alarm crouch, or a chick keeping low), 0 or 1. */
    public float crouch;
    /** The take-off (BirdMotion.launch) and the landing (BirdMotion.land), 0..1. */
    public float launch,land;
    /** A chick, and how hard it begs. */
    public float chick,beg;
    /** A number of its own, 0..1, so two birds on one mound never move alike. */
    public float individual;
}
