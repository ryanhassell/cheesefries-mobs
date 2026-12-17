package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** MORE FAUNA MF-B10 (design/more-fauna/vicuna.md 9). THE RENDER CONTRACT of the vicuna: what the install's model (MF-I10) reads off the
 *  entity, and the one hook MF-V2 fills with sound. The server decides every {@link Pose} (the entity's {@code Vicuna.Work}, the same
 *  names); nothing here is eased: the renderer fills it each frame from the synced pose, the shorn flag and the UUID. */
public final class VicunaRenderState extends LivingEntityRenderState {
    /** Every state the model draws. */
    public enum Pose {IDLE,WALK,PACE,GALLOP,GRAZE,DRINK,WATCH,ALARM,DUST_ROLL,KUSH,SLEEP}
    /** Every sound the vicuna makes (MF-V2 gives each an event: {@code mob.vicuna.<name>}). */
    public enum Voice {ALARM("alarm"),HUM("hum"),CRIA_HUM("cria.hum"),SNORT("snort"),ROLL("roll");
        /** The part of the event name: {@code mob.vicuna.<part>}. */
        public final String part;
        Voice(String part) {this.part=part;}
    }
    /** The animal's name in its events. */
    public static final String ANIMAL="vicuna";

    public Pose pose=Pose.IDLE;
    /** The fleece is off: the shorn skin. A skin flag, not a state. */
    public boolean shorn;
    public boolean male;
    /** 0 to 1 from the UUID: puts its ear flicks and chewing out of step with the next vicuna. */
    public float individual=.31F;

    /** MF-V2: one call per voice event the animal makes plays its event where it stands ({@link FaunaVoiceHook}); a young animal's voice is its own event. */
    public void voice(Voice voice) {FaunaVoiceHook.play(this,ANIMAL,voice.part,individual);}
}
