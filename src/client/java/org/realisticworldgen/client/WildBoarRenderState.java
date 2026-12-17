package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** MORE FAUNA MF-B2 (wild_boar.md 9). THE RENDER CONTRACT of the wild boar: what the install's model (MF-I2) reads off the entity, and the
 *  one hook MF-V1 fills with sound. No renderer is registered here: the animal is dark until MF-I2 lists it live.
 *
 *  <p>{@link Pose} is every state of the design: the server decides the ones it can ({@link org.realisticworldgen.fabric.fauna.WildBoar.Work})
 *  and the client adds the three gaits from the speed ({@link #gait}: walk duty .65, trot .48, gallop .33). The synced tell number is turned
 *  into the 0 to 1 {@link #tell} by {@code Tell.progress}. The sow is the same rig at the attribute scale with the tusks hidden
 *  ({@link #male}). Nothing here is eased: the renderer fills it each frame. */
public final class WildBoarRenderState extends LivingEntityRenderState {
    /** Every state the model draws. */
    public enum Pose {IDLE,WALK,TROT,GALLOP,ROOT,CHEW,RUB,ALARM,CHARGE,SLEEP,SWIM}
    /** Every sound the boar makes (MF-V1 gives each an event, {@code mob.wild_boar.<name>}). */
    public enum Voice {GRUNT("grunt"),ROOT("root"),SNORT("snort"),SQUEAL("squeal"),PIGLET_SQUEAK("piglet.squeak");
        /** The part of the event name: {@code mob.wild_boar.<part>}. */
        public final String part;
        Voice(String part) {this.part=part;}
    }
    /** The animal's name in its events. */
    public static final String ANIMAL="wild_boar";

    public Pose pose=Pose.IDLE;
    /** A male has the tusks and the larger cheek; a sow is the same rig with the tusks hidden. */
    public boolean male;
    /** 0 to 1 from the UUID: puts the tail swing and ear flicks out of step with the next boar. */
    public float individual=.37F;
    /** 0 to 1 through the 20-tick tell of a charge (crest up, head low, the stamp). */
    public float tell;
    /** 0 walk, 1 trot, 2 gallop: read from the speed. */
    public int gait;
    /** MF-I2: the pose the animal was in before {@link #pose} and how far through the change it is (0 to 1). The model is one object for every boar, so
     *  the renderer keeps each boar's own easing and hands the model both ends; the model blends them. */
    public Pose from=Pose.IDLE;
    public float blend=1F;

    /** MF-V1: one call per voice event the animal makes plays its event where it stands ({@link FaunaVoiceHook}); a young animal's voice is its own event. */
    public void voice(Voice voice) {FaunaVoiceHook.play(this,ANIMAL,voice.part,individual);}
}
