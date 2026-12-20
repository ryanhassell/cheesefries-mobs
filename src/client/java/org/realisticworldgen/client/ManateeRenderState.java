package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.fauna.Manatee;

/** MORE FAUNA MF-B20 (manatee.md 9). THE RENDER CONTRACT of the manatee: what the install's model reads off the entity, and the one
 *  hook MF-V4 fills with sound. The install (MF-I20) writes {@code ManateeModel} and {@code ManateeRenderer} to this; there is no
 *  temporary renderer, and the animal is dark ({@code MoreFaunaContent.LIVE}) until it has one.
 *
 *  <p>{@link #pose} is every state of the design, decided by the server ({@link Manatee.Pose}): {@code IDLE} (hang), {@code SWIM},
 *  {@code DESCEND}, {@code GRAZE}, {@code RISE}, {@code BREATHE} (held at the top), {@code REST}, {@code DUCK}, {@code NURSE} (a calf) and
 *  {@code STRANDED} (out of the water: belly flat, head and paddle lift and drop). The synced state and phase come off the entity; the
 *  renderer fills the rest each frame. */
public final class ManateeRenderState extends LivingEntityRenderState {
    /** Every sound the manatee makes (MF-V4, manatee.md 8). */
    public enum Voice {BREATH("breath"),CHIRP("chirp"),CHEW("chew"),CALF_SQUEAK("calf.squeak");
        /** The part of the event name: {@code mob.<animal>.<part>}. */
        public final String part;
        Voice(String part) {this.part=part;}
    }
    /** The animal's name in its events. */
    public static final String ANIMAL="manatee";

    public Manatee.Pose pose=Manatee.Pose.IDLE;
    /** 0 to 1 through the state's cycle: the graze's work, the duck's roll, a nurse. */
    public float phase;
    /** Signed grazing pulse. Positive moves the muzzle toward world +X at yaw zero. */
    public float nuzzle;
    /** 0 to 1 from the UUID: puts its breath, its flipper drift and its paddle out of step with the next manatee. */
    public float individual=.37F;
    /** One adult in three carries an olive algae film over the back and the top of the paddle (never a calf). */
    public boolean algae;
    /** A calf: its own darker skin, no algae. */
    public boolean calf;
    /** The turn, -1 to 1, from the change in body yaw (the install fills it; flippers go out on a turn). */
    public float turn;
    /** MF-I20. How much of each {@link Manatee.Pose} the drawn pose is (index = ordinal, the weights sum to 1): the renderer eases them
     *  toward the entity's pose over a few ticks, so a change of state is a blend and never a snap. Null draws the pose alone. */
    public float[] weight;

    /** MF-V4: plays the voice's event where the animal is ({@link FaunaVoiceHook}). The server already plays each at its cause, so a caller
     *  uses the hook only for a voice the server cannot time. */
    public void voice(Voice voice) {FaunaVoiceHook.play(this,ANIMAL,voice.part,individual);}
}
