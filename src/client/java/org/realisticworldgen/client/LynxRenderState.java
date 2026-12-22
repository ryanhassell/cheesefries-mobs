package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** MORE FAUNA MF-B5 (lynx.md 9). THE RENDER CONTRACT of the lynx: what the install's model (MF-I5) reads off the entity, and the one
 *  hook MF-V1 fills with sound. No renderer is written here: the animal stays dark until the install lists it.
 *
 *  <p>{@link Pose} is every state of the design: the server decides the ones it can ({@link org.realisticworldgen.fabric.fauna.Lynx.Work})
 *  and the client adds the two gaits from the speed ({@link #gait}). Nothing here is eased: the renderer fills it each frame. */
public final class LynxRenderState extends LivingEntityRenderState {
    /** Every state the model draws (RUSH is also the flight gait; POUNCE is the last 10 ticks of a rush that reaches its prey). */
    public enum Pose {IDLE,WALK,TROT,STALK,CROUCH,RUSH,POUNCE,EAT,GROOM,REST,SLEEP,HISS,CALL}
    /** Every sound the lynx makes (MF-V1 gives each an event {@code mob.lynx.<name>}). */
    public enum Voice {CALL("call"),HISS("hiss"),GROWL("growl"),KITTEN_MEW("kitten.mew");
        /** The part of the event name: {@code mob.lynx.<part>}. */
        public final String part;
        Voice(String part) {this.part=part;}
    }
    /** The animal's name in its events. */
    public static final String ANIMAL="lynx";

    /** Full identity for pose easing. The ear and glance phase repeats every 65,536 values. */
    java.util.UUID animationId;
    public Pose pose=Pose.IDLE;
    /** The winter coat (grey-buff, paler, fainter spots) or the summer one (rufous-buff); the kitten has its own skin. */
    public boolean winter;
    public boolean baby;
    /** 0 to 1 from the UUID: puts its ear flicks and glances out of step with the next lynx. */
    public float individual=.31F;
    /** 0 walk, 1 trot: read from the speed. */
    public int gait;

    /** MF-V1: one call per voice event the animal makes plays its event where it stands ({@link FaunaVoiceHook}); a young animal's voice is its own event. */
    public void voice(Voice voice) {FaunaVoiceHook.play(this,ANIMAL,voice.part,individual);}
}
