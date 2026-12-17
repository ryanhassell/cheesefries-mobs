package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SMALL FAUNA 2.16 (SF2-22). What the krill cloud's model needs this frame: a count, a seed, the scatter, and whether the lights are on.
 *  Nothing per krill: the model cuts every member's place from these and the clock ({@link SwarmDraw#volume}). */
public final class KrillSwarmRenderState extends LivingEntityRenderState {
    /** How many krill the cloud stands for (30 to 60); the model draws at most 48 and none beyond the cull distance. */
    public int count=40;
    /** The swarm's seed: every member's place is cut from it. */
    public int seed;
    /** 0 at rest to 1 at the start of a scatter, easing back to 0 over 40 ticks. */
    public float flee;
    /** Night: the photophore texels are drawn bright (the glow layer). */
    public boolean night;
}
