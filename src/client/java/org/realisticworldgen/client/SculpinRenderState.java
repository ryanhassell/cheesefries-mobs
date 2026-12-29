package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SF-13 look candidates. What one sculpin needs of the entity this frame; the studio sets every scalar outright, the
 *  entity would ease to them. */
public final class SculpinRenderState extends LivingEntityRenderState {
    /** 0..1 through ONE hop along the bed (crouch, push, low arc, landing); 0 when it is not hopping. */
    public float hop;
    /** 0..1 through ONE settle after a landing: the fins flare out in turn, the fish presses to the bed and goes still. */
    public float settle;
    /** 0..1 how far the pectoral fans are spread (the contract's {@code fins}); 1 when it sits still. */
    public float fins=1;
    /** A number of its own, 0 to 1 (from the UUID), that puts its fins, its tail and its breath out of step with the next. */
    public float individual;
    public float bucketSizeSample=-1;
}
