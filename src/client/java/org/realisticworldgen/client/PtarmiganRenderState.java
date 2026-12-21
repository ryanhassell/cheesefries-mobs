package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SF2-53. What the ptarmigan model needs of one bird this frame (the woodpecker's state, with the ground bird's states in place of the
 *  bark's): everything is 0..1 and eased where the animal eases it. */
public final class PtarmiganRenderState extends LivingEntityRenderState {
    /** How far it is in the air (eased on the client by the animal). */
    public float fly;
    /** The flight phase: how hard it is climbing (the flush's whirr) and how far into its arrival it is (the cup and brake). */
    public float climb,land;
    /** The take-off, 0 to 1: the crouch, the spring and the first strokes (the animal's {@code BirdMotion}). */
    public float launch;
    /** The freeze: how low it is lying. */
    public float crouch;
    /** The snow roost: how far it has sunk into the snow. */
    public float roost;
    /** A peck, 0 (head up) to 1 (bill at the ground). */
    public float peck;
    /** Elapsed ticks of the snow bath, zero when inactive. */
    public float bathTime;
    /** The male's spring display: the head thrown up, the tail fanned, the wings bowed. */
    public float display;
    /** Whether this one is a chick (the baby look: a big head, little wings). */
    public float chick;
    /** The skin this frame, one whole-coat swap (set by the renderer). */
    public net.minecraft.resources.Identifier texture;
    /** A number of its own, 0 to 1, so two birds in one flock never move alike. */
    public float individual;
}
