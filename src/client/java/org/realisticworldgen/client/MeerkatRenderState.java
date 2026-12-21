package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** MORE FAUNA MF-B8 (design/more-fauna/meerkat.md 9). THE RENDER CONTRACT of the meerkat: what the install's model (MF-I8) reads off the
 *  entity, and the one hook the voices card (MF-V2) fills. No renderer here: the meerkat is dark until its install lists it as live.
 *
 *  <p>{@link State} is every state of the design: the server decides the ones it can ({@code Meerkat.State}) and the client adds WALK and
 *  RUN from the speed. {@link #sink} is the burrow amount (UNDER is 1, PEEK holds .6); {@link #scan} the sentinel's head yaw target
 *  (-1 to 1); {@link #guarded} that a sentinel is up near it. Nothing here is eased: the renderer fills it each frame. */
public final class MeerkatRenderState extends LivingEntityRenderState {
    /** Every state the model draws. PLAY is pups only. */
    public enum State {IDLE,WALK,RUN,FORAGE,EAT,SENTRY,ALARM,PEEK,BASK,SPRAWL,GROOM,PLAY}
    /** Every sound the meerkat makes (MF-V2 gives each an event: alarm, watch, chatter, pup.beg, hurt). */
    public enum Voice {ALARM("alarm"),WATCH("watch"),CHATTER("chatter"),PUP_BEG("pup.beg"),HURT("hurt");
        /** The part of the event name: {@code mob.meerkat.<part>}. */
        public final String part;
        Voice(String part) {this.part=part;}
    }
    /** The animal's name in its events. */
    public static final String ANIMAL="meerkat";

    public State state=State.IDLE;
    /** 0 up to 1 fully under the ground; PEEK holds .6. */
    public float sink;
    /** -1 to 1: the sentinel's head turned left to right, in steps. */
    public float scan;
    /** Elapsed ticks holding live prey in the forepaws, or -1 for an ordinary chew. */
    public float peckTicks=-1;
    /** A sentinel is up within 12 blocks (the foragers look up half as often). */
    public boolean guarded;
    public boolean isBaby;
    /** 0 to 1 from the UUID: puts its blink and its tail twitch out of step with the next meerkat. */
    public float individual=.37F;

    /** MF-V2: one call per voice event the animal makes plays its event where it stands ({@link FaunaVoiceHook}); a young animal's voice is its own event. */
    public void voice(Voice voice) {FaunaVoiceHook.play(this,ANIMAL,voice.part,individual);}
}
