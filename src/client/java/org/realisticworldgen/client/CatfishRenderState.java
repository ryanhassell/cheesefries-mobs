package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SMALL FAUNA 2.9 (SF-28). What the catfish model needs of one catfish this frame (the contract of {@link
 *  org.realisticworldgen.fabric.fauna.Catfish}): the barbel sweep phase and how hard it sweeps, how far it has settled on the
 *  bed, and the number of its own. The S of a swimming catfish comes from the base state's walk position and speed. */
public final class CatfishRenderState extends LivingEntityRenderState {
    /** The barbel sweep phase: a number that grows with time, one whole sweep per 1.0. */
    public float barbels;
    /** How hard the barbels sweep, 0 (hanging) to 1 (tasting the water hard). */
    public float sweep;
    /** 0..1 how far it has settled on the bed: low, pectorals braced, the tail curled round, the gills the only pump. */
    public float settled;
    /** A number of its own, 0 to 1 (from the UUID), that puts its barbels, its tail and its drift out of step with the next. */
    public float individual;
    /** Interpolated escape effort. */
    public float flee;
}
