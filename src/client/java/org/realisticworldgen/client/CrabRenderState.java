package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** R289. What the crab model needs of one crab this frame. The gait comes from the walk animation the game already
 *  tracks; everything else is the crab's own three moods -- running for water, standing its ground, or going under. */
public final class CrabRenderState extends LivingEntityRenderState {
    /** A number of its own, 0 to 1, that puts this crab's breathing, eyestalks and claw out of step with its neighbours'. */
    public float individual;
    /** How alarmed it is, 0 calm to 1 fleeing: the body drops onto its legs and the gait shortens and quickens. */
    public float alarm;
    /** How far into the threat display, 0 to 1: claws up and open, the body reared, held there and trembling. */
    public float threat;
    /** How far into the wet sand, 0 standing on it to 1 buried with only the eyestalks showing. */
    public float buried;
    /** Ticks through a single pick at the wet strand, zero otherwise. */
    public float siftTime;
}
