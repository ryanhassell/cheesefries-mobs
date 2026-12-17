package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SMALL FAUNA 2.15 (SF-26). What the swarm model needs of one shrimp swarm this frame. The swarm entity carries only a count, a
 *  scatter and a seed; the model turns those and the clock into a place and a pose for each of its shrimp
 *  ({@link ShrimpSwarmLayout}), so there is no per-shrimp state anywhere. */
public final class ShrimpSwarmRenderState extends LivingEntityRenderState {
    /** How many shrimp the swarm stands for (4 to 12); the model draws at most 12 and none beyond the cull distance. */
    public int count=8;
    /** The swarm's seed: every member's path is cut from it. */
    public int seed;
    /** Ticks since the scare in the layout's time ({@link ShrimpSwarmLayout#LOOK_PER_TICK} per game tick), or -1 at rest. */
    public float since=-1;
    /** Studio only: the layout's drift periods are swapped for ones a ninety-tick preview loops on. */
    public boolean loop;
}
