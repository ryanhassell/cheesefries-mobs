package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.EntityRenderState;

/** SMALL FAUNA 2.7 (SF2-51, the install of SF2-13). What the snail model needs of one snail this frame (the contract of 2.7:
 *  withdrawn, inverted, glide, variant). The snail is a plain Entity, not a living one, so this is an {@link EntityRenderState}; the
 *  eased scalars are the entity's own client-side {@code shut} and {@code flip}. */
public final class SnailRenderState extends EntityRenderState {
    /** 0 garden brown, 1 garden pale, 2 pond lymnaea (tall spire), 3 pond ramshorn (flat disc). */
    public int variant;
    /** 0 out, 1 right inside the shell. */
    public float withdrawn;
    /** 0 on its feet, 1 hanging upside down under the surface film. */
    public float inverted;
    /** Where the surface film is, in model units over the box floor (inverted only). */
    public float surface;
    /** The foot ripple, in cycles. */
    public float glide;
    /** 0..1 how fast it is crawling: the weight of the pedal wave. */
    public float speed;
    /** 0..1 from the UUID: puts its sway and its stalks out of step with the next snail's. */
    public float individual;
    /** Its heading, degrees. */
    public float yaw;
}
