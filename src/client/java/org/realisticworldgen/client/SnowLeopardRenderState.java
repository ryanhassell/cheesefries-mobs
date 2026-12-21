package org.realisticworldgen.client;

import org.realisticworldgen.fabric.fauna.BigFaunaCall;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.fauna.SnowLeopard;
import org.realisticworldgen.fabric.fauna.SnowLeopardDefendGoal;
import org.realisticworldgen.fabric.mob.Tell;

/** BIG FAUNA BF-B3 (2.5 item 4), read by the install BF-I3. THE RENDER CONTRACT of the snow leopard: what {@link SnowLeopardModel} reads off the
 *  entity, and the one hook BF-V fills with sound.
 *
 *  <p>{@link Pose} is every state of the design (1.4): the server decides the ones it can
 *  ({@link org.realisticworldgen.fabric.fauna.SnowLeopard.Work}) and the client adds the gaits from the speed ({@link #gait}). The synced
 *  hiss number is turned into the 0 to 1 {@link #hiss} by {@code Tell.progress}. The client eases only the two ledge poses. */
public final class SnowLeopardRenderState extends LivingEntityRenderState {
    /** Every state the model draws. */
    public enum Pose {IDLE,WALK,STALK,GALLOP,CROUCH,POUNCE,LEAP,EAT,REST,SLEEP,HISS,SWIPE}
    public enum Voice {CHUFF,MEW,YOWL,HISS}

    /** The walk animation speed (0..1) above which a cat that is doing nothing else walks, and the one above which it gallops. */
    public static final float MOVING_AT=.02F,GALLOP_AT=.75F;

    public Pose pose=Pose.IDLE;
    float recline=1,doze=1;
    void ledge(int lyingTicks,int sleepingTicks,float partial) {
        recline=ease((lyingTicks-1+partial)/SnowLeopard.LIE_TICKS);
        doze=ease((sleepingTicks-1+partial)/SnowLeopard.DOZE_TICKS);
    }
    private static float ease(float t) {
        t=Math.clamp(t,0,1);
        return t*t*(3-2*t);
    }
    /** 0 to 1 from the UUID: puts its ear flicks and tail twitches out of step with the next cat. */
    public float individual=.31F;
    /** 0 to 1 through the 12-tick hiss that comes before a swipe. */
    public float hiss;
    /** 0 walk, 1 stalk (belly low), 2 gallop: read from the speed and the stalk state. */
    public int gait;

    public void voice(Voice voice) {
        BigFaunaCall call=switch(voice) {
            case CHUFF -> BigFaunaCall.SNOW_LEOPARD_CHUFF;
            case MEW -> BigFaunaCall.SNOW_LEOPARD_MEW;
            case YOWL -> BigFaunaCall.SNOW_LEOPARD_YOWL;
            case HISS -> BigFaunaCall.SNOW_LEOPARD_HISS;
        };
        FaunaVoiceHook.play(this,call,individual);
    }

    /** Reads the entity: the server's work state, and the gait the speed adds to a cat that is only IDLE. Pure over its arguments. */
    public void from(SnowLeopard cat,float walkSpeed) {
        individual=cat.individual();
        hiss=Tell.progress(cat.hissSync(),SnowLeopardDefendGoal.HISS_TICKS);
        pose=poseOf(cat.work(),walkSpeed);
        gait=pose==Pose.GALLOP?2:pose==Pose.STALK||pose==Pose.CROUCH?1:0;
    }

    /** The pose of a server work state at a walk speed: IDLE becomes WALK or GALLOP from the speed; every other state keeps its own pose. */
    public static Pose poseOf(SnowLeopard.Work work,float walkSpeed) {
        return switch(work) {
            case STALK->Pose.STALK;case CROUCH->Pose.CROUCH;case POUNCE->Pose.POUNCE;case LEAP->Pose.LEAP;case EAT->Pose.EAT;
            case REST->Pose.REST;case SLEEP->Pose.SLEEP;case HISS->Pose.HISS;case SWIPE->Pose.SWIPE;
            case IDLE->walkSpeed>GALLOP_AT?Pose.GALLOP:walkSpeed>MOVING_AT?Pose.WALK:Pose.IDLE;
        };
    }
}
