package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SMALL FAUNA 2.25 (SF2-31): the comb jelly's render contract: {@code beat} (the comb beat's phase 0..1), {@code flash} (0..1), {@code night}
 *  (0..1), the rainbow {@code phase} (0..5) the glow sheet is chosen by, {@code individual} (0..1, puts one jelly's drift out of step with the
 *  next) and {@code turn} (-1..1, the yaw rate the body leans into and the lobes and tentacles trail). */
public class CombJellyRenderState extends LivingEntityRenderState {
    public float beat,flash,night,individual,turn;
    public int phase;
    public boolean inWater=true;
}
