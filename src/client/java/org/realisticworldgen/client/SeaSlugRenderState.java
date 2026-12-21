package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.EntityRenderState;

/** SMALL FAUNA 2.22 (SF2-56). What the sea slug model (look B) needs of one slug this frame: the render contract of {@code SeaSlug}
 *  ({@code withdrawn}, {@code sway}, {@code glide}, {@code variant}). A sea slug is a non-living crawler, so this is a plain
 *  {@link EntityRenderState}. Every scalar is the value the entity has eased to; the studio sets them outright. */
public final class SeaSlugRenderState extends EntityRenderState {
    /** Colour variant: 0 SPANISH_SHAWL, 1 LEMON, 2 OPALESCENT, 3 ROSE. Chooses the skin, never the geometry. */
    public int variant;
    /** The slug's heading, degrees (the crawler's yaw). */
    public float yaw;
    /** A number of its own, 0 to 1 (from the UUID), that puts its sway, its horns and its glide out of step with the next. */
    public float individual;
    /** 0..1 how far it is gliding (the foot's wave running down the sole). */
    public float glide;
    /** The glide's phase in radians (the crawler's {@code glide()}: it advances with the distance crept). */
    public float wave;
    /** 0..1 how hard the cerata are swaying (a current, a nudge, grazing). */
    public float sway;
    /** 0..1 how far the rhinophores and the gill plume are drawn in. Only those two: the body never withdraws. */
    public float withdraw;
    /** Elapsed ticks of the two grazing strokes, zero when crawling. */
    public float graze;
    /** Signed head turn toward a nearby kelp holdfast, eased from zero and back. */
    public float holdfast;
}
