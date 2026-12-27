package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.BeaverMeal;
import org.realisticworldgen.fabric.mob.MobBehaviour;

/** R301, R334. What the beaver model needs of one beaver this frame. */
public final class BeaverRenderState extends LivingEntityRenderState {
    /** What it is doing, which decides the pose: the model reads this and nothing else switches. */
    public MobBehaviour.Doing doing=MobBehaviour.Doing.IDLE;
    /** 0 to 1 through the current piece of work, synced from the server so the teeth bite and the mud goes in on the
     *  same tick on both sides. */
    public float phase;
    /** How far it is up on its haunches working -- gnawing or building -- eased, 0 to 1. */
    public float work;
    /** How far it is into carrying a log: the log part appears with it and the head goes down. */
    public float haul;
    /** How lately it slapped its tail, 1 on the tick and falling away. */
    public float slap;
    /** How far it is into the water, 0 walking to 1 swimming. */
    public float swim;
    /** Render-only paddle blend and bank contact. The meal check still uses actual water. */
    public float stroke=-1,bank;
    /** A number of its own, 0 to 1, that puts its breath and its ears out of step with the rest of the colony. */
    public float individual;
    /** Both partners count from the same server tick. No wood-working phase is used. */
    public float meal=-1;
    public float sharingTime() {
        return swim==0&&haul<.1F&&slap==0&&BeaverMeal.pose(isBaby,doing)?meal:-1;
    }
    public boolean twig() {
        return doing==MobBehaviour.Doing.BROWSE&&haul<.1F&&slap==0;
    }
    public boolean piebald;
}
