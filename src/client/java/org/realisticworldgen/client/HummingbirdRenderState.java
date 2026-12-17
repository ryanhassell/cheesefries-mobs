package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SF2-52. What the hummingbird model needs of one bird this frame (the render contract of design 2.10, plus the shared bird contract). */
public final class HummingbirdRenderState extends LivingEntityRenderState {
    /** How far it is aloft, 0 perched to 1 flying. */
    public float fly;
    /** How far it is hovering at a flower. */
    public float hover;
    /** The sip, 0..1: the bill and head dip at the flower. */
    public float sip;
    /** Torpid on a cold night: fluffed round and still, 0 or 1. */
    public float fluff;
    /** A courtship or chase display, 0..1: the tail fans wide. */
    public float display;
    /** The take-off (BirdMotion.launch) and the landing (BirdMotion.land), 0..1. */
    public float launch,land;
    /** A chick, and how hard it begs. */
    public float chick,beg;
    /** Whether it is a male (the skin: the gorget), and whether he flashes it (facing the viewer). */
    public boolean male,flash;
    /** A perched male lifting his chin to a viewer who is in front of him, 0..1 (look A's flash pose: the throat to the viewer). */
    public float chin;
    /** A number of its own, 0..1, so two birds at one flower never move alike. */
    public float individual;
}
