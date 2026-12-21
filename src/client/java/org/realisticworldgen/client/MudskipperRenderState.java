package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SMALL FAUNA 2.11 (SF-30). What the mudskipper model needs of one mudskipper this frame: the render contract of
 *  {@code Mudskipper}. Every show is a PROGRESS 0..1 through one run of that show, or -1 when it is not on; the entity (or the
 *  studio) sets them outright. The crutch walk is vanilla's {@code walkAnimationPos} (a phase, 0..1 per stride) and
 *  {@code walkAnimationSpeed}; whether it is in water is vanilla's {@code isInWater}. */
public final class MudskipperRenderState extends LivingEntityRenderState {
    /** A number of its own, 0 to 1 (from the UUID): which side its tail curls to, its tremor, its blink. */
    public float individual;
    /** Progress through one skip or leap (the tail curls, SNAPS, the flick throws it clear, it lands chest first); -1 when on the mud. */
    public float hop=-1;
    /** Progress through the male's display (up on straight arms, the mouth gaping, both sails raised); -1 when not. */
    public float display=-1;
    /** Progress through one peck at the mud (the head dips, the jaw snaps); -1 when not. */
    public float peck=-1;
    /** Progress through a loop of lying low in the shallows (-1: the model sets it itself while it is in water and not sliding). */
    public float bask=-1;
    /** Progress through the slide back into the water (a lean, a shove with both arms swept back, nose first under); -1 when not. */
    public float slide=-1;
    /** How far the resting fish is rolling onto a flank to wet it. */
    public float bathDip;
    /** 0..1: how fast it is moving through the water (the arms swept back, the tail beating); only read in water. */
    public float swim;
    /** The tail's phase in radians, accumulated by the entity so the beat rate can change without a jump. */
    public float beat;
    /** 0..1 fleeing: the sails go down and the head goes forward. */
    public float flee;
    /** 0..1 moisture: a dry mudskipper (below .4) lowers its sails. */
    public float moist=1;
}
