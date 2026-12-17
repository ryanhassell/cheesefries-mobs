package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SMALL FAUNA 2.14 (SF-30). What the archerfish model needs of one fish this frame: the render contract of {@code Archerfish}
 *  (every scalar is the value the entity has eased to; the studio sets them outright). */
public final class ArcherfishRenderState extends LivingEntityRenderState {
    /** 0..1: how far the body is tilted up (27 degrees), the mouth to the surface. */
    public float aim;
    /** 0 when not spitting, else 0..1 since the shot left the mouth: the lower jaw drops and snaps shut, the body recoils. */
    public float spit;
    /** 0..1 how near the top its back is (1 at the surface): a fish hanging at the top bobs less, so it never breaks the water. */
    public float surface;
    /** 0..1 while it flees a heron, a pelican or an otter: the dart, a hard S-curve with the fins pinned and the dorsal laid flat. */
    public float flee;
    /** 0..1: cruising rather than hovering. */
    public float swim;
    /** The tail's phase in radians, which the entity accumulates, so the beat rate can change without a jump. */
    public float beat;
    /** A number of its own, 0 to 1 (from the UUID). */
    public float individual;
}
