package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** PF-CAN-B. What the canary model needs of one bird this frame: the woodpecker's contract reduced to what a small finch does. Every field is
 *  0 to 1 and already eased by {@link CanaryRenderer}; the studio fills the same fields by hand. A chick is {@code isBaby} (its own model). */
public final class CanaryRenderState extends LivingEntityRenderState {
    /** How far it is in the air, 0 on the ground or a perch to 1 flying. */
    public float fly;
    /** Singing: the body pitched up, the head thrown back, the shrug of the wings. */
    public float sing;
    /** A peck at a seed: the head dips, 0 to 1 to 0. */
    public float peck;
    /** A chick's begging: the head thrown up. */
    public float beg;
    /** How low a startled chick is tucked against the ground. */
    public float duck;
    /** A number of its own, 0 to 1, so two birds never move alike. */
    public float individual;
}
