package org.realisticworldgen.client;

import org.realisticworldgen.fabric.fauna.BigFaunaCall;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.fauna.GreySeal;

/** BIG FAUNA grey seal: THE RENDER CONTRACT, what {@code GreySealModel} and {@code GreySealRenderer} read off the entity, and the one hook
 *  BF-V fills with sound. The install (BF-I4) has landed: the model and renderer draw from this, and the renderer picks the bull, cow or
 *  pup skin from {@link #male} and {@code isBaby}.
 *
 *  <p>{@link Pose} is every state of the design (1.5): the server decides the ones it can ({@link GreySeal.Work}) and the client adds the
 *  galumph (belly down on land, fore flippers bracing) from the speed. A pup is {@code isBaby} (the base class's), born white. */
public final class GreySealRenderState extends LivingEntityRenderState {
    /** Every state the model draws. */
    public enum Pose {IDLE,GALUMPH,HAUL,SWIM,DIVE,BOTTLE,CATCH,FLEE,SLEEP,NURSE}
    public enum Voice {MOAN,PUP_WAIL,SNORT}

    public Pose pose=Pose.IDLE;
    public float bottle;
    /** True for a bull (the long Roman nose, darker, blotched; the bull is the same type at scale 1.1, the cow at .9). */
    public boolean male;
    /** 0 to 1 from the UUID: puts the bottle bob, the blink and the flipper scratch out of step with the next seal. */
    public float individual=.37F;

    /** Reads the entity: the synced state and the speed (a seal out of the water that is moving galumphs). */
    public void from(GreySeal seal,boolean moving) {
        male=seal.male();
        individual=seal.individual();
        var work=seal.work();
        pose=poseOf(work,moving,seal.isInWater());
    }

    static Pose poseOf(GreySeal.Work work,boolean moving,boolean wet) {
        return switch(work) {
            case HAUL->Pose.HAUL;case SWIM->Pose.SWIM;case DIVE->Pose.DIVE;
            case BOTTLE->wet?Pose.BOTTLE:moving?Pose.GALUMPH:Pose.IDLE;
            case CATCH->Pose.CATCH;
            case FLEE->moving&&!wet?Pose.GALUMPH:Pose.FLEE;case SLEEP->Pose.SLEEP;case NURSE->Pose.NURSE;
            default->moving&&!wet?Pose.GALUMPH:Pose.IDLE;
        };
    }

    public void voice(Voice voice) {
        BigFaunaCall call=switch(voice) {
            case MOAN -> BigFaunaCall.GREY_SEAL_MOAN;
            case PUP_WAIL -> BigFaunaCall.GREY_SEAL_PUP_WAIL;
            case SNORT -> BigFaunaCall.GREY_SEAL_SNORT;
        };
        FaunaVoiceHook.play(this,call,individual);
    }
}
