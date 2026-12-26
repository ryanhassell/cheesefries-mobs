package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** R300. What the reindeer model needs of one animal this frame. */
public final class ReindeerRenderState extends LivingEntityRenderState {
    /** How far it is into a run, 0 walking to 1 bounding. It is not a faster walk: at 1 the legs go in front and back
     *  pairs and the whole body rises and falls once a stride. */
    public float run;
    /** Head and forehoof, 0 to 1. Follow active powder cues directly and ease back after the phase resets. */
    public float dig;
    /** How far it has frozen and looked up, 0 easy to 1 head high with the ears locked forward. */
    public float alert;
    /** Whether this one carries a full head of antlers. Not every animal does, and a herd of identical racks reads as
     *  a row of copies. */
    public boolean antlered=true;
    /** A number of its own, 0 to 1, so a herd never moves as one body. */
    public float individual;
}
