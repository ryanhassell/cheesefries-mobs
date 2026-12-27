package org.realisticworldgen.client;

import org.realisticworldgen.fabric.fauna.BigFaunaCall;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.fauna.Hippo;
import org.realisticworldgen.fabric.fauna.HippoWarnGoal;
import org.realisticworldgen.fabric.mob.Tell;

/** BIG FAUNA BF-B7 (2.5 item 4), read by the install BF-I7. THE RENDER CONTRACT of the hippo: what {@link HippoModel} reads off the entity, and the one hook
 *  BF-V fills with sound.
 *
 *  <p>{@link Pose} is every state of the design (1.8): the server decides the ones it can ({@link org.realisticworldgen.fabric.fauna.Hippo.Work})
 *  and the client adds the two gaits from the speed ({@link #gait}). The synced tell number is turned into the 0 to 1 {@link #tell} by
 *  {@code Tell.progress}; {@link #waterline} is the water over the feet (blocks) the submerge pose puts the top plane at. Nothing here is eased: the
 *  renderer fills it each frame. */
public final class HippoRenderState extends LivingEntityRenderState {
    /** Every state the model draws. */
    public enum Pose {IDLE,WALK,TROT,SUBMERGE,SURFACE,BED_WALK,GRAZE,YAWN,CHARGE,SLEEP}
    public enum Voice {HONK,GRUNT,YAWN,CALF_SQUEAK}

    /** The walk animation speed (0..1) above which a hippo that is doing nothing else walks, and the one above which it trots. */
    public static final float MOVING_AT=.02F,TROT_AT=.8F;

    public Pose pose=Pose.IDLE;
    /** 0 to 1 from the UUID: puts its ear flicks and glances out of step with the next hippo. */
    public float individual=.41F;
    /** The water over the feet, blocks (0 on land). */
    public float waterline;
    /** 0 to 1 through the 40-tick warning yawn or the 20-tick wind-up after a hit. */
    public float tell;
    /** Visual return from an interrupted warning. The actual tell stays cancelled. */
    public float warningWeight,warningEnd;
    static final float YAWN_EDGE=.18F;
    /** 0 walk, 1 trot: read from the speed. */
    public int gait;

    public void voice(Voice voice) {
        BigFaunaCall call=switch(voice) {
            case HONK -> BigFaunaCall.HIPPO_HONK;
            case GRUNT -> BigFaunaCall.HIPPO_GRUNT;
            case YAWN -> BigFaunaCall.HIPPO_YAWN;
            case CALF_SQUEAK -> BigFaunaCall.HIPPO_CALF_SQUEAK;
        };
        FaunaVoiceHook.play(this,call,individual);
    }

    /** Reads the entity: the server's work state, and the gait the speed adds to a hippo that is only IDLE. Pure over its arguments. */
    public void from(Hippo hippo,float walkSpeed) {from(hippo,walkSpeed,0F);}

    /** As {@link #from(Hippo,float)}, with the frame's partial tick: the synced tell steps in whole ticks, so the progress is eased by the fraction of the
     *  tick that has run (a tell not yet begun stays 0, and it never passes 1). */
    public void from(Hippo hippo,float walkSpeed,float partialTicks) {
        individual=hippo.individual();
        waterline=hippo.waterline();
        var work=hippo.work();
        tell=smoothTell(work,hippo.tellSync(),partialTicks);
        pose=poseOf(work,walkSpeed);
        gait=pose==Pose.TROT||pose==Pose.CHARGE?1:0;
        releaseWarning(hippo.lastYawn,hippo.tickCount-hippo.lastYawnTick,partialTicks);
    }

    void releaseWarning(int end,int age,float partial) {
        warningWeight=warningEnd=0;
        int length=HippoWarnGoal.YAWN_TICKS;
        if(end<=0||end>=length||isBaby||pose==Pose.YAWN||pose==Pose.CHARGE||pose==Pose.SLEEP)return;
        // Use at most the authored closing interval. A barely opened or nearly closed jaw needs less.
        float duration=Math.min(length*YAWN_EDGE,Math.min(end,length-end));
        float elapsed=age<=0?0:age-1+partial;
        if(elapsed>=duration)return;
        float t=Math.clamp(elapsed/duration,0F,1F);
        warningEnd=end/(float)length;
        warningWeight=1-t*t*(3-2*t);
    }

    /** The tell's progress, 0 to 1, with the partial tick added to the ticks it has run; 0 while no tell runs. */
    public static float smoothTell(Hippo.Work work,int synced,float partialTicks) {
        if(synced<=0) return 0F;
        int duration=work==Hippo.Work.YAWN?HippoWarnGoal.YAWN_TICKS:Tell.STANDARD;
        return Math.min(1F,(Tell.ticks(synced)+Math.max(0F,Math.min(1F,partialTicks)))/duration);
    }

    /** The pose of a server work state at a walk speed: IDLE becomes WALK or TROT from the speed; every other state keeps its own pose. */
    public static Pose poseOf(Hippo.Work work,float walkSpeed) {
        return switch(work) {
            case SUBMERGE->Pose.SUBMERGE;case SURFACE->Pose.SURFACE;case BED_WALK->Pose.BED_WALK;case GRAZE->Pose.GRAZE;
            case YAWN,CHARGE_TELL->Pose.YAWN;case CHARGE->Pose.CHARGE;case SLEEP->Pose.SLEEP;
            case IDLE->walkSpeed>TROT_AT?Pose.TROT:walkSpeed>MOVING_AT?Pose.WALK:Pose.IDLE;
        };
    }
}
