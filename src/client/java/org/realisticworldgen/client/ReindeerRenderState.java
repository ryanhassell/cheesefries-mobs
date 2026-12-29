package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** R300. What the reindeer model needs of one animal this frame. */
public final class ReindeerRenderState extends LivingEntityRenderState {
    /** Blend from walk or trot into the gallop. */
    public float run;
    /** Fraction of the current stride, or -1 for a preview driven by vanilla walk position. */
    float stridePhase=-1, trot;
    final float[] stanceShift=new float[4];
    /** How far into the harness the moving adult leans. */
    public float pull;
    /** Head and forehoof, 0 to 1. Follow active powder cues directly and ease back after the phase resets. */
    public float dig;
    /** Head only. The muzzle meets the top of a single dry layer. */
    public float lick;
    /** How far it has frozen and looked up, 0 easy to 1 head high with the ears locked forward. */
    public float alert;
    /** Whether this one carries a full head of antlers. Not every animal does, and a herd of identical racks reads as
     *  a row of copies. */
    public boolean antlered=true;
    /** A number of its own, 0 to 1, so a herd never moves as one body. */
    public float individual;
}
