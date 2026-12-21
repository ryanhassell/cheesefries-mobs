package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.Whale;
import org.realisticworldgen.fabric.WhaleDisplay;

/** R319. What the whale model needs of one animal this frame. */
public final class WhaleRenderState extends LivingEntityRenderState {
    public Whale.Work work=Whale.Work.CRUISE;
    /** 0 to 1 through whatever it is doing, from the server, so a breach lands on the same tick for everyone. */
    public float phase;
    /** How far up at the surface it is, eased: a whale rising is a rise and not a teleport. */
    public float up;
    /** How far through a roll, and how far through a breach. */
    public float roll,leap;
    public boolean leftRoll;
    public WhaleDisplay.Release release=WhaleDisplay.Release.NONE;
    /** R349. How far into a lunge through a baitball -- nose up, jaws wide -- and how full the throat is after it. */
    public float lunging,gulp;
    /** R432. How it is really moving (see {@link org.realisticworldgen.fabric.mob.SwimMotion}): the tail stroke's own
     *  phase in radians, the effort 0 to 1, the turn -1 to 1 (positive to its right) and its pitch in radians, nose down
     *  positive. */
    public float stroke,effort,turn,pitch;
    /** A number of its own, 0 to 1, so two whales in sight of each other do not beat as one body. */
    public float individual;
}
