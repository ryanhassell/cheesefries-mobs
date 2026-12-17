package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SMALL FAUNA 2.29 (SF2-35 look B r2, installed by SF3 install card SF2-59). What one sidewinder needs of the entity this frame; the
 *  studio sets every scalar outright, the entity would ease to them. Every value but the phase is 0..1. */
public final class SidewinderRenderState extends LivingEntityRenderState {
    /** 0..1 the gait phase, eased across the wrap by the renderer. */
    public float wind;
    /** 0..1 how much of a sidewinding walk it is doing (0 = at rest, a gentle S). */
    public float moving;
    /** 0..1 how deep it is sunk into the sand (the entity's own 0..BURIED_DEPTH over BURIED_DEPTH). */
    public float bury;
    /** 0..1 coiled (buried by day, basking): the head laid up over the coil, the horns clear. */
    public float coil;
    /** 0..1 the rattle: the horseshoe coil, the neck raised in an S, the tail up and the rattle blurring. */
    public float rattle;
    /** 0 at rest, .5 aimed (the cock), 1 lunging. */
    public float strike;
    /** +1 or -1: which hand it sidewinds to. */
    public int side=1;
    /** 0 to 1 from the UUID: puts its scanning and its rattle flick out of step with the next snake. */
    public float individual;
}
