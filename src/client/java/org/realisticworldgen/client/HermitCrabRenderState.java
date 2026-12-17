package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** R316. What the hermit crab model needs of one crab this frame. */
public final class HermitCrabRenderState extends LivingEntityRenderState {
    /** How big a shell it is wearing, 0 the smallest a crab starts in to 1 the biggest a beach ever offers. The shell is
     *  scaled by this and the animal is not: a hermit crab in a shell two sizes too small is the same crab, and that is
     *  exactly what a player is meant to be able to see. */
    public float shell;
    /** How far it has outgrown the shell it is in, 0 to 1. At 1 the abdomen no longer fits and the aperture will not close,
     *  so the crab sits proud of it and the soft body shows. */
    public float outgrown;
    /** How far it is withdrawn, 0 out to 1 right inside with the big claw across the aperture. */
    public float hide;
    /** How far it is out of its shell altogether, 0 wearing one to 1 naked on the sand between two of them. */
    public float bare;
    /** How far it is reaching into a shell to measure it, 0 to 1: the claws go in and the body turns over it. */
    public float reach;
    /** A number of its own, 0 to 1, that puts its step, its antennae and its eyestalks out of step with the next crab's. */
    public float individual;
}
