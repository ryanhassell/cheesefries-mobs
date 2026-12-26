package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.mob.MobBehaviour;

/** R365, R334. What the river otter model needs of one otter this frame. */
public final class RiverOtterRenderState extends LivingEntityRenderState {
    public MobBehaviour.Doing doing=MobBehaviour.Doing.IDLE;
    /** 0 to 1 through the current piece of work, synced from the server. */
    public float phase;
    /** Adult recoil after a resisted take, zero outside the gesture. */
    public float recoil;
    /** How far it is into the water, 0 bounding ashore to 1 swimming. */
    public float swim;
    /** How far it is into a slide: 1 on its belly going down the chute. */
    public float slide;
    /** How hard it is working the water: 1 running a fish down. */
    public float chase;
    /** 0..1 eased turn in a paired swim. */
    public float bank;

    float playBank() {
        if(doing!=MobBehaviour.Doing.PLAY&&doing!=MobBehaviour.Doing.IDLE) return 0;
        return bank*swim*(1-slide)*(1-chase);
    }
    /** OT-5. 1 when it is in water with its eyes out (isInWater and not isUnderWater), 0 under water or ashore, eased
     *  over a few hundredths of a block of depth so the pose does not snap as the head breaks the surface. Computed on
     *  the client from the water around it: no new synced data. */
    public float surfaced;
    /** A number of its own, 0 to 1, that puts its breath and its whiskers out of step with the rest of the family. */
    public float individual;
}
