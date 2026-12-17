package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** R291. What the blind cave fish model needs of one fish this frame. Two eased weights and the number that puts this
 *  animal's beat out of step with its neighbours': a shoal all holding station on one current must still be a shoal of
 *  individuals, or it reads as one object with fins. */
public final class BlindCaveFishRenderState extends LivingEntityRenderState {
    /** A number of its own, 0 to 1, from the entity's UUID. */
    public float individual;
    /** How far into the current-hold it is, 0 drifting to 1 stiff and facing upstream. */
    public float hold;
    /** How far into the flinch, 0 calm to 1 a C-start. */
    public float startle;
}
