package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SF2-52. What the kingfisher model needs of one bird this frame (the render contract of design 2.9, plus the shared bird contract). */
public final class KingfisherRenderState extends LivingEntityRenderState {
    /** How far it is aloft, 0 perched to 1 flying. */
    public float fly;
    /** How far it is in a hover over the water. */
    public float hover;
    /** The dive, 0..1: the ease-in the entity sends (0 when it is not diving). */
    public float plunge;
    /** The fish prop in the bill, 0 or 1. */
    public float carry;
    /** Whether it is beating the fish on the perch, and the phase of the swing it is in (0..1). */
    public float beating,swing;
    /** The head-bob act on the perch, 0..1 (0 when it is not bobbing). */
    public float bob;
    /** A preen bout, 0..1, or -1 when it is not preening. */
    public float preen=-1;
    /** Crouching on the nest or an alarm crouch, 0 or 1. */
    public float crouch;
    /** The take-off (BirdMotion.launch) and the landing (BirdMotion.land), 0..1. */
    public float launch,land;
    /** A chick, and how hard it begs. */
    public float chick,beg;
    /** Whether it is a male (the skin: the female's lower bill is orange). */
    public boolean male;
    /** A number of its own, 0..1, so two birds on one limb never move alike. */
    public float individual;
}
