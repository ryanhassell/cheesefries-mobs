package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.fauna.Octopus;

/** SMALL FAUNA 2.23 (SF2-29, installed by SF2-57): what {@link OctopusModel} needs of one octopus this frame. The studio sets
 *  every scalar outright; the entity eases to them. The colour state chooses the skin, never the geometry, and is a plain state
 *  (no previous skin, no blend: a swap is one whole-skin change). */
public class OctopusRenderState extends LivingEntityRenderState {
    public Octopus.Skin skin=Octopus.Skin.CALM;
    /** A number of its own, 0 to 1 (from the UUID), that puts its arms out of step with the next octopus's. */
    public float individual;
    /** 0..1 how far it is in its den: low, arms tucked under, only the eyes and the arm tips out. */
    public float den;
    /** The arm gait phase in cycles ({@link OctopusModel#STRIDE} units of ground a cycle), and 0..1 how fast it is crawling. */
    public float crawl,walk;
    /** 0..1 through ONE pounce (gather, web spread, release); 0 = none. */
    public float pounce;
    /** 0..1 how far it is jetting, and 0..1 through the one pulse of the mantle (a slow refill, then a hard squeeze). */
    public float jetting,jetPhase;
    /** The curious reach of the front-right arm: out and back, 0 at both ends and 1 half way; 0 = none. */
    public float reach;
    /** A den-bound shell inspection, signed by the reaching side. */
    public float brush,sweep;
}
