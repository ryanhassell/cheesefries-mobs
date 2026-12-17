package org.realisticworldgen.client;

import org.realisticworldgen.fabric.fauna.BigFaunaCall;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.fauna.MarineIguana;

/** BIG FAUNA BF-B10 (2.5 item 4). THE RENDER CONTRACT of the marine iguana: what the install's model reads off the entity, and the one hook
 *  BF-V fills with sound. The install (BF-I10) is {@link MarineIguanaModel} and {@link MarineIguanaRenderer}.
 *
 *  <p>{@link Pose} is every state of the design (1.11): the server decides the ones it can ({@link org.realisticworldgen.fabric.fauna.MarineIguana.Work})
 *  and the client adds the two gaits from the speed ({@link #gait}). The sneeze's salt puff is the entity event
 *  ({@link org.realisticworldgen.fabric.fauna.MarineIguana#SNEEZE_EVENT}), a particle the entity itself throws on the client; the SNEEZE pose
 *  is the head thrown back for its 14 ticks. Nothing here is eased: the renderer fills it each frame. */
public final class MarineIguanaRenderState extends LivingEntityRenderState {
    /** Every state the model draws. */
    public enum Pose {IDLE,WALK,TROT,BASK,SWIM,CLING_GRAZE,SNEEZE,FREEZE}
    public enum Voice {SNEEZE,HISS}

    /** The animation speed (0..1) above which an iguana that is doing nothing else walks, and the one above which it trots. */
    public static final float MOVING_AT=.02F,TROT_AT=.7F;

    public Pose pose=Pose.IDLE;
    /** 0 to 1 from the UUID: puts its head bob, blink and tail wave out of step with the next iguana. */
    public float individual=.37F;
    /** Whether it is a male (the breeding male is a skin: red and teal). */
    public boolean male;
    /** Whether a male is in breeding dress (red and teal): the skin is installed, but nothing sets this yet (no season or breeding signal exists on the entity; user decision owed). */
    public boolean breeding;
    /** A hatchling. */
    public boolean hatchling;
    /** 0 walk, 1 trot: read from the speed. */
    public int gait;
    /** 0 to 1 through the 14 ticks of the sneeze (the head's toss); 0 when none runs. */
    public float sneeze;

    public void voice(Voice voice) {
        BigFaunaCall call=switch(voice) {
            case SNEEZE -> BigFaunaCall.MARINE_IGUANA_SNEEZE;
            case HISS -> BigFaunaCall.MARINE_IGUANA_HISS;
        };
        FaunaVoiceHook.play(this,call,individual);
    }

    /** Reads the entity: the server's work state, the gait the speed adds to an iguana that is only IDLE, the sex, the age, the sneeze's progress. */
    public void from(MarineIguana iguana,float walkSpeed,float partialTicks) {
        individual=iguana.individual();
        male=iguana.male();
        hatchling=iguana.hatchling();
        sneeze=iguana.sneezeProgress(partialTicks);
        pose=poseOf(iguana.work(),walkSpeed);
        gait=pose==Pose.TROT?1:0;
    }

    /** The pose of a server work state at a walk speed: IDLE becomes WALK or TROT from the speed; every other state keeps its own pose. */
    public static Pose poseOf(MarineIguana.Work work,float walkSpeed) {
        return switch(work) {
            case BASK->Pose.BASK;case SWIM->Pose.SWIM;case CLING_GRAZE->Pose.CLING_GRAZE;case SNEEZE->Pose.SNEEZE;case FREEZE->Pose.FREEZE;
            case IDLE->walkSpeed>TROT_AT?Pose.TROT:walkSpeed>MOVING_AT?Pose.WALK:Pose.IDLE;
        };
    }
}
