package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.fauna.CuttlefishRules;

/** MORE FAUNA MF-B16 (design/more-fauna/cuttlefish.md 9). THE RENDER CONTRACT of the common cuttlefish: what the install's model reads off
 *  the entity, and the one hook MF-V4 fills with sound. MF-I16 writes {@code CuttlefishModel} and {@code CuttlefishRenderer} to this and
 *  animates every {@link Pose}; until then the animal has no renderer and is not in {@code MoreFaunaContent.LIVE}.
 *
 *  <p>{@link Pose} is the server's mode ({@code Cuttlefish.mode()}) plus STRANDED (not in water, from {@code inWater}). The skin byte is
 *  {@link #skin}; CLOUDS is three frames the renderer picks with {@link CuttlefishRules#cloudsFrame(int,float)} from the tick count and
 *  {@link #individual}, so the bands stream with no extra sync. Nothing here is eased: the renderer fills it each frame. */
public final class CuttlefishRenderState extends LivingEntityRenderState {
    /** Every state the model draws. */
    public enum Pose {HOVER,SWIM,SETTLE,STALK,STRIKE,DEIMATIC,JET,STRANDED}
    /** Every sound the cuttlefish makes (MF-V4, cuttlefish.md 8). */
    public enum Voice {SQUIRT("squirt"),FLICK("flick"),STRIKE("strike");
        /** The part of the event name: {@code mob.<animal>.<part>}. */
        public final String part;
        Voice(String part) {this.part=part;}
    }
    /** The animal's name in its events. */
    public static final String ANIMAL="cuttlefish";

    public Pose pose=Pose.HOVER;
    /** The bed skin, PALE or CLOUDS. */
    public CuttlefishRules.Skin skin=CuttlefishRules.Skin.SAND;
    /** 0 to 1 from the UUID: puts its fin wave and its clouds out of step with the next cuttlefish's. */
    public float individual=.31F;
    /** The fin wave's accumulated phase, in cycles (faster in SWIM). */
    public float fin;
    /** 0..1: the first arm pair lifted (STALK, STRIKE). */
    public float armRaise;
    /** 0..1: flattened with the arms spread (DEIMATIC). */
    public float flatten;
    /** 0..1..0 over a strike's six ticks: the tentacles out and back. */
    public float tentacle;
    /** Ticks into a settle (twenty ticks of fin flicks, then the rest). */
    public int settleAge;
    /** Ticks since the ink went up (-1 when none): the pseudomorph's age. */
    public int inkAge=-1;
    /** MF-I16: the weight of each {@link Pose} (by ordinal) while the renderer eases one pose into the next; null draws {@link #pose} alone. */
    public float[] weight;

    /** MF-V4: plays the voice's event where the animal is ({@link FaunaVoiceHook}). The server already plays each at its cause, so a caller
     *  uses the hook only for a voice the server cannot time. */
    public void voice(Voice voice) {FaunaVoiceHook.play(this,ANIMAL,voice.part,individual);}
}
