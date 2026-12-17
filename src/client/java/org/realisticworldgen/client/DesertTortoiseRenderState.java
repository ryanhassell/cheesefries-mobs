package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.fauna.DesertTortoise;

/** MORE FAUNA MF-B7 (design/more-fauna/desert_tortoise.md 9). THE RENDER CONTRACT of the desert tortoise: what the install's model
 *  reads off the entity, and the one hook MF-V2 fills with sound. The install (MF-I7) writes {@code DesertTortoiseModel} and
 *  {@code DesertTortoiseRenderer} to this; every {@link State} is drawn.
 *
 *  <p>{@link State} is {@link DesertTortoise.State}, decided on the server from what the goals have it doing
 *  ({@link DesertTortoise#stateOf}); the walk is read from the speed. Nothing here is eased: the renderer fills it each frame. */
public final class DesertTortoiseRenderState extends LivingEntityRenderState {
    /** Every state the model draws. */
    public DesertTortoise.State state=DesertTortoise.State.IDLE;
    /** Every sound the tortoise makes (MF-V2 gives each an event). */
    public enum Voice {HISS("hiss"),GRUNT("grunt"),MUNCH("munch"),YOUNG_HISS("young.hiss");
        /** The part of the event name: {@code mob.desert_tortoise.<part>}. */
        public final String part;
        Voice(String part) {this.part=part;}
    }
    /** The animal's name in its events. */
    public static final String ANIMAL="desert_tortoise";

    /** 0 to 1 through the current piece of work (the dig's cut, the bite, a breath). */
    public float phase;
    /** Shut in the shell: head and legs in, the plastron down. */
    public boolean withdrawn;
    /** The male carries the gular horn (the female skin hides it). */
    public boolean male;
    /** The juvenile: its own layer at the age scale. */
    public boolean juvenile;
    /** 0 to 1 from the UUID: puts its breath, its look and its foreleg shift out of step with the next tortoise. */
    public float individual=.37F;

    /** MF-I7. The EASED channels the renderer fills (0 to 1 each, {@link DesertTortoiseEase}): the contract's state and
     *  {@link #withdrawn} switch, these ease. The head, then the forelegs, then the hind legs go in (and come out in that order),
     *  so the three shut channels are separate. The walk reads {@code walkAnimationPos} and {@code walkAnimationSpeed}. */
    public float shut,shutFore,shutHind,dig,graze,burrow,brumate,swim;

    /** MF-V2: one call per voice event the animal makes plays its event where it stands ({@link FaunaVoiceHook}); a young animal's voice is its own event. */
    public void voice(Voice voice) {FaunaVoiceHook.play(this,ANIMAL,voice.part,individual);}
}
