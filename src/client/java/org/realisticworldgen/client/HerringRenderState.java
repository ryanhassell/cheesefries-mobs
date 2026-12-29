package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SMALL FAUNA SF-29 (the herring installed). What the herring model needs of one herring this frame: the render contract of
 *  design 2.3 and 2.10 ({@code individual}, {@code swim}, {@code flee}, {@code flash}, {@code inWater}). */
public final class HerringRenderState extends LivingEntityRenderState {
    /** 0..1 the swim cycle's speed (how hard it is beating). */
    public float swim;
    /** 0..1: 1 inside a bait ball or in a fright (the beat shivers three times as fast, the dorsal lies, the pectorals clamp). */
    public float flee;
    /** 0..1 the body-roll flash of a turn; above .5 the renderer draws the flash skin. */
    public float flash;
    /** Sign of the actual change of heading. The flash supplies its magnitude. */
    public float turnSide=1F;
    /** A number of its own, 0 to 1 (from the UUID): individual beat and amplitude. */
    public float individual;
    public float bucketSizeSample=-1;
    public boolean inWater;
}
