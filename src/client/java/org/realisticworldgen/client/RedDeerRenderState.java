package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.fauna.AntlerYear;
import org.realisticworldgen.fabric.mob.ClashGoal;

/** MORE FAUNA MF-B1 (red_deer.md 9). THE RENDER CONTRACT of the red deer: what the install's model (MF-I1, MF-I1a) reads off the
 *  entity, and the one hook MF-V1 fills with sound. There is no renderer here: the animal is dark until its install card lists it
 *  in {@code MoreFaunaContent.LIVE} and writes {@code RedDeerModel} and {@code RedDeerRenderer} to this.
 *
 *  <p>{@link State} is every state the model draws; the server decides the ones it can ({@code RedDeer.Work}) and the client adds
 *  the three gaits from the speed ({@link #gait}). Nothing here is eased: the renderer fills it each frame. */
public final class RedDeerRenderState extends LivingEntityRenderState {
    /** Every state the model draws. */
    public enum State {IDLE,WALK,TROT,GALLOP,SWIM,GRAZE,ALERT,LIE,ROAR,CLASH,CAST,LICK}
    /** Every sound the red deer makes (MF-V1 gives each an event). */
    public enum Voice {ROAR("roar"),BARK("bark"),CLASH("clash"),CALF_BLEAT("calf.bleat");
        /** The part of the event name: {@code mob.red_deer.<part>}. */
        public final String part;
        Voice(String part) {this.part=part;}
    }
    /** The animal's name in its events. */
    public static final String ANIMAL="red_deer";
    public enum Sex {STAG,HIND}
    public enum Coat {SUMMER,WINTER}

    public State state=State.IDLE;
    /** The stag's rack stage (never read for a hind or a calf): HARD, HALF, CAST, BUD or VELVET. */
    public AntlerYear.Stage rack=AntlerYear.Stage.HARD;
    /** In HALF, the antler that has fallen is on this side (true: the left); the other is still on. */
    public boolean halfSide;
    public Sex sex=Sex.HIND;
    public Coat coat=Coat.SUMMER;
    public boolean baby;
    /** 0 to 1 from the UUID: puts its ear flicks and glances out of step with the next deer. */
    public float individual=.31F;
    /** 0 to 1 through the piece of work that has a phase (a graze's bite, the roar). */
    public float phase;
    /** Height above the ground in blocks. Kept through the transition out of a lick. */
    public float saltHeight;
    /** The beat of a clash in progress, or null. */
    public ClashGoal.Beat beat;
    /** 0 walk, 1 trot, 2 gallop: read from the speed. */
    public int gait;
    /** MF-I1a: the weight of each {@link State} (by ordinal) while the renderer eases one state into the next; null draws {@link #state} alone. */
    public float[] weight;

    /** MF-V1: one call per voice event the animal makes plays its event where it stands ({@link FaunaVoiceHook}); a young animal's voice is its own event. */
    public void voice(Voice voice) {FaunaVoiceHook.play(this,ANIMAL,voice.part,individual);}
}
