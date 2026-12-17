package org.realisticworldgen.client;

import org.realisticworldgen.fabric.fauna.BigFaunaCall;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.fauna.Crocodile;
import org.realisticworldgen.fabric.mob.AmbushGoal;
import org.realisticworldgen.fabric.mob.Tell;

/** BIG FAUNA BF-B8 (2.5 item 4). THE RENDER CONTRACT of the crocodile: what the install's model reads off the entity, and the one hook BF-V fills
 *  with sound. The install (BF-I8) is {@link CrocodileModel} and
 *  {@link CrocodileRenderer}.
 *
 *  <p>{@link Pose} is every state of the design (1.9): the server decides the ones it can
 *  ({@link org.realisticworldgen.fabric.fauna.Crocodile.Work}) and the client adds the crawl, the high walk and the swim stroke from the speed
 *  and the water ({@link #gait}). The synced tell number is turned into the 0 to 1 {@link #tell} by {@code Tell.progress} against
 *  {@code AmbushGoal.TELL_TICKS}, so the model holds its tell pose for exactly as long as the behaviour does. Nothing here is eased: the
 *  renderer fills it each frame. */
public final class CrocodileRenderState extends LivingEntityRenderState {
    /** Every state the model draws. */
    public enum Pose {IDLE,CRAWL,HIGH_WALK,SWIM,SUBMERGE,BASK,GAPE,SLIDE,STALK,LUNGE,EAT,STAND}
    public enum Voice {HISS,SNAP,BELLOW,CHIRP}

    public Pose pose=Pose.IDLE;
    /** 0 to 1 from the UUID: puts the blink, the tail sway and the jaw gape out of step with the next crocodile. */
    public float individual=.42F;
    /** 0 to 1 through the 20-tick wind-up that comes before a lunge. */
    public float tell;
    /** 0 to 1 through the 6 ticks of the lunge itself (the strike and the recovery); 0 when none runs. */
    public float lunge;
    /** A hatchling (harmless, a fifth the size). */
    public boolean hatchling;
    /** 0 crawl (belly on the ground), 1 high walk, 2 swim: read from the speed and the water. */
    public int gait;

    /** Reads the entity: the server's work state, the gait the speed adds to a crocodile that is only IDLE, the age, the tell and the lunge clocks. */
    public void from(Crocodile croc,float walkSpeed,float partialTicks) {
        individual=croc.individual();
        hatchling=croc.hatchling();
        tell=smoothTell(croc.tellSync(),partialTicks);
        lunge=croc.lungeProgress(partialTicks);
        pose=poseOf(croc.work(),walkSpeed);
        gait=pose==Pose.HIGH_WALK?1:pose==Pose.SWIM||pose==Pose.SUBMERGE?2:0;
    }

    /** The tell's progress, 0 to 1, with the partial tick added to the ticks it has run; 0 while no tell runs. */
    public static float smoothTell(int synced,float partialTicks) {
        if(synced<=0) return 0F;
        return Math.min(1F,(Tell.ticks(synced)+Math.max(0F,Math.min(1F,partialTicks)))/AmbushGoal.TELL_TICKS);
    }

    /** The animation speed (0..1) above which a crocodile that is doing nothing else crawls at all, and the one above which it high-walks. */
    // The 24-tick high walk occurs at a walk speed of about .327.
    public static final float MOVING_AT=.02F,HIGH_AT=.32F;

    /** The pose of a server work state at a walk speed: IDLE becomes CRAWL or HIGH_WALK from the speed; every other state keeps its own pose. */
    public static Pose poseOf(Crocodile.Work work,float walkSpeed) {
        return switch(work) {
            case SWIM->Pose.SWIM;case SUBMERGE->Pose.SUBMERGE;case BASK->Pose.BASK;case GAPE->Pose.GAPE;case SLIDE->Pose.SLIDE;
            case STAND->Pose.STAND;case STALK->Pose.STALK;case LUNGE->Pose.LUNGE;case EAT->Pose.EAT;
            case IDLE->walkSpeed>HIGH_AT?Pose.HIGH_WALK:walkSpeed>MOVING_AT?Pose.CRAWL:Pose.IDLE;
        };
    }

    public void voice(Voice voice) {
        BigFaunaCall call=switch(voice) {
            case HISS -> BigFaunaCall.CROCODILE_HISS;
            case SNAP -> BigFaunaCall.CROCODILE_SNAP;
            case BELLOW -> BigFaunaCall.CROCODILE_BELLOW;
            case CHIRP -> BigFaunaCall.CROCODILE_HATCHLING_CHIRP;
        };
        FaunaVoiceHook.play(this,call,individual);
    }
}
