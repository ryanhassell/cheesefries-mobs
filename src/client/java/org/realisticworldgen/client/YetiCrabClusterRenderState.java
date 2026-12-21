package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SMALL FAUNA 2.24 (SF2-30). What the yeti crab cluster's model needs this frame: a count, a seed, and the crab that has just dropped off
 *  the wall. Nothing per crab: the model cuts every member's place from these and the clock ({@link SwarmDraw#wall}). The face the wall is
 *  on is the entity's body yaw (the renderer sets it), so the whole cluster turns to its wall. */
public final class YetiCrabClusterRenderState extends LivingEntityRenderState {
    /** How many crabs the cluster stands for (3 to 5). */
    public int count=4;
    /** The cluster's seed: every crab's place, phase and period are cut from it. */
    public int seed;
    /** The index of the crab that has just dropped off (-1: none) and how far through its drop it is, 0 to 1. */
    public int dropIndex=-1;
    public float drop=-1F;
    /** Signed vertical flow in the three columns across the wall. */
    float negativeX,middle,positiveX;

    float flow(float across) {
        // A member shuffling across a block edge changes posture gradually.
        float mix=Math.clamp((Math.abs(across)-.35F)/.30F,0,1);
        return middle+mix*((across<0?negativeX:positiveX)-middle);
    }
}
