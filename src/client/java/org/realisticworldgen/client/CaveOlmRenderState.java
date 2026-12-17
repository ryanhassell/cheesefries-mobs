package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** R292. What the cave olm model needs of one olm this frame: how far out of its stillness it is, how far through a
 *  take it is, and the number that stops two of them in the same pool wafting their gills in time. */
public final class CaveOlmRenderState extends LivingEntityRenderState {
    /** A number of its own, 0 to 1, from the entity's UUID. */
    public float individual;
    /** 0 lying on the bottom, 1 swimming with the whole-body ripple. */
    public float stir;
    /** 0 to 1 through a take, straight from the goal that is running it, so the lunge lands on the same tick on both
     *  sides rather than on a timer the client kept for itself. */
    public float take;
}
