package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SMALL FAUNA 2.17 (SF2-23). What the brine shrimp cloud's model needs this frame: a count, a seed, the scatter and the feeding pose. Nothing per shrimp:
 *  the model cuts every member's place from these and the clock ({@link SwarmDraw#volume}). */
public final class BrineShrimpSwarmRenderState extends LivingEntityRenderState {
    /** How many shrimp the cloud stands for (6 to 16); the model draws them all, and none beyond the cull distance. */
    public int count=10;
    /** The swarm's seed: every member's place is cut from it. */
    public int seed;
    /** 0 at rest to 1 at the start of a scatter, easing back to 0 over 40 ticks. */
    public float flee;
    /** Eased surface feeding, suppressed during scatter. */
    public float filtering;
}
