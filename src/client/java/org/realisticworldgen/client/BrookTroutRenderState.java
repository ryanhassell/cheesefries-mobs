package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SMALL FAUNA 2.6 (SF-25). What the brook trout model needs of one trout this frame (the render contract of {@code BrookTrout}).
 *  Every scalar is the value the entity would have eased to; the studio sets them outright. */
public final class BrookTroutRenderState extends LivingEntityRenderState {
    /** The wave's phase, radians. The caller advances it by speed, so the model never decides how fast it swims. */
    public float beat;
    /** 0..1 how hard it is swimming (the speed over the ground), and how hard it is fleeing (an otter, a heron, a bear). */
    public float swim,flee;
    /** 0..1 how far it is holding station facing the current; leaping out; striking (the dart); rising to a fly. */
    public float hold,leap,dart,rise;
    /** 0..1 how fast the dart is still winding up (the rise of {@code dart} over the last tick, scaled): the C-bend of the fast start. */
    public float dartRise;
    /** Blocks a tick, up positive: tips the nose up on the way out of a leap and down on the way back in. */
    public float climb;
    /** A number of its own, 0 to 1 (from the UUID), that puts its fins and its beat out of step with the next, and picks the side the C-bend goes. */
    public float individual;
    public float bucketSizeSample=-1;
}
