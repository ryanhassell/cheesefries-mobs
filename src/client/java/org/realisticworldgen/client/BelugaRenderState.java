package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** MORE FAUNA MF-B11 (beluga.md 9). THE RENDER CONTRACT of the beluga: what the install's model (MF-I11) reads off the entity, and the
 *  one hook MF-V3 fills with sound. Until the install there is no renderer and the animal is not in {@code MoreFaunaContent.LIVE}.
 *
 *  <p>{@link Pose} is every state of the design, written by {@code Beluga.Work} on the server (the client adds nothing). The 0 to 1
 *  {@link #progress} is how far through the state it is: the roll of a RUB, the song's beat, the head-up of a SPYHOP, the breath. Nothing
 *  here is eased: the renderer fills it each frame. */
public final class BelugaRenderState extends LivingEntityRenderState {
    /** Every state the model draws. */
    public enum Pose {IDLE,SWIM,FLEE,BLOW,DIVE,SING,RUB,FEED,SPYHOP}
    /** Every sound the beluga makes (MF-V3 gives each an event {@code mob.beluga.<part>}). */
    public enum Voice {TRILL("trill"),WHISTLE("whistle"),CLICK("click"),SQUEAL("squeal"),BLOW("blow"),CALF_SQUEAK("calf.squeak");
        /** The part of the event name: {@code mob.beluga.<part>}. */
        public final String part;
        Voice(String part) {this.part=part;}
    }
    /** The animal's name in its events. */
    public static final String ANIMAL="beluga";

    public Pose pose=Pose.IDLE;
    /** 0 to 1 through the current state. */
    public float progress;
    /** Whether it has moulted this year: the white skin when true, the yellowed one when false. */
    public boolean moulted;
    /** A bull: the same model at scale 1.12. */
    public boolean bull;
    /** A calf: the slate skin, the same parts at scale .4 with the head 1.3 times. */
    public boolean calf;
    /** 0 to 1 from the UUID: puts its flipper scull, glances and fluke drift out of step with the next beluga. */
    public float individual=.37F;
    /** MF-I11: the weight of each {@link Pose} (by ordinal) while the renderer eases one state into the next; null draws {@link #pose} alone. */
    public float[] weight;

    /** MF-V3: one call per voice event the animal makes plays its event where it stands ({@link FaunaVoiceHook}); the calf's voice is its own event. */
    public void voice(Voice voice) {FaunaVoiceHook.play(this,ANIMAL,voice.part,individual);}
}
