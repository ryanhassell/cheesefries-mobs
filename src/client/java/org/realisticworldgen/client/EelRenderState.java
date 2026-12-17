package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SMALL FAUNA 2.12 (SF-26). What the eel model needs of one eel this frame (the render contract of
 *  {@code fabric.fauna.Eel}). Every scalar is the value the entity has eased to; the studio sets them outright. */
public final class EelRenderState extends LivingEntityRenderState {
    /** 0..1 from the UUID: puts one eel's wave and idle sway out of step with the next. */
    public float individual=.37F;
    /** The wave's phase in TURNS (the entity's sine phase over 2 pi, wrapped to 0..1). */
    public float swim;
    /** 0..1 how hard it swims: 0 lying on the bed, 1 the night swim or a flight. */
    public float effort;
    /** 0..1 how far it is under the bed: only a short neck and the head show. */
    public float buried;
    /** 0..1 how far it is crossing land: a bigger, shorter S, the head up, the ribbon fin laid flat. */
    public float land;
    /** 0..1 through a lunge: the jaw gapes and the head darts. */
    public float snap;
}
