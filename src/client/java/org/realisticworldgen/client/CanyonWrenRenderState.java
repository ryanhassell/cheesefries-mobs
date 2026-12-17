package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SF2-52. What the canyon wren model needs of one bird this frame (the render contract of design 2.12, plus the shared bird contract). */
public final class CanyonWrenRenderState extends LivingEntityRenderState {
    /** How far it is aloft, 0 perched to 1 flying. */
    public float fly;
    /** 1 while the body is held against a rock face (the wall pose), else 0. */
    public float cling;
    /** Progress through a wall hop, 0..1 (0 when not hopping). */
    public float hop;
    /** How far the bill is in a crack, 0..1 (an amplitude: in over the first third, held, out over the last). */
    public float probe;
    /** Progress through a bob, 0..1, or -1 when it is not bobbing. */
    public float bob=-1;
    /** Progress through the song's cascade, 0..1, or -1 when it is not singing. */
    public float sing=-1;
    /** Progress through a preen bout, 0..1, or -1 when it is not preening. */
    public float preen=-1;
    /** Hopping about on a ledge or the ground: how hard (0..1) and where in the two-hops-and-a-pause cycle (0..1). */
    public float moving,hopPhase;
    /** Crouching on the nest or in an alarm crouch, 0 or 1. */
    public float crouch;
    /** The wingbeat cycle in the air, 0..1. */
    public float beat;
    /** The take-off (BirdMotion.launch) and the landing (BirdMotion.land), 0..1. */
    public float launch,land;
    /** A chick, and how hard it begs. */
    public float chick,beg;
    /** A number of its own, 0..1, so two birds on one ledge never move alike. */
    public float individual;
}
