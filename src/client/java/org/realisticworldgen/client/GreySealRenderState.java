package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.fauna.BigFaunaCall;
import org.realisticworldgen.fabric.fauna.GreySeal;

/** A seal's current clip, outgoing clip and elapsed client ticks in each. */
public final class GreySealRenderState extends LivingEntityRenderState {
    /** Every state the model draws. */
    public enum Pose {IDLE,GALUMPH,HAUL,SWIM,DIVE,BOTTLE,CATCH,FLEE,SLEEP,NURSE}
    public enum Voice {MOAN,PUP_WAIL,SNORT}

    public Pose pose=Pose.IDLE,previous;
    public float poseAge,previousAge,bottle;
    int swimLead;
    /** True for a bull (the long Roman nose, darker, blotched; the bull is the same type at scale 1.1, the cow at .9). */
    public boolean male;
    /** 0 to 1 from the UUID: puts the bottle bob, the blink and the flipper scratch out of step with the next seal. */
    public float individual=.37F;

    public void from(GreySeal seal,float partialTicks) {
        male=seal.male();
        individual=seal.individual();
        boolean wet=seal.isInWater();
        bottle=wet?seal.bottle(partialTicks):0;
        var clock=seal.renderClock();
        if(clock==null) {
            pose=poseOf(seal.work(),walkAnimationSpeed>GreySealRenderer.MOVING_AT,wet);
            previous=null;
            swimLead=0;
            poseAge=previousAge=0;
            return;
        }
        readClock(clock,seal.tickCount,partialTicks);
        if(pose==Pose.SWIM&&wet&&seal.work()==GreySeal.Work.BOTTLE) pose=Pose.BOTTLE;
    }

    void readClock(GreySeal.RenderClock clock,int tick,float partialTicks) {
        pose=poseOf(clock.current(),clock.stride(),false);
        previous=clock.previous()==null?null:poseOf(clock.previous(),clock.previousStride(),false);
        swimLead=clock.swimLead();
        poseAge=tick-clock.since()+partialTicks;
        previousAge=tick-clock.previousSince()+partialTicks;
    }

    /** Two ticks per blink, with the timing offset by each seal's UUID. */
    boolean eyesClosed() {
        return switch(pose) {
            case SLEEP->true;
            case IDLE,HAUL,NURSE,GALUMPH->!isInWater&&(ageInTicks+individual*173)%173<2;
            default->false;
        };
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
