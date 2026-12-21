package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** MORE FAUNA MF-B4 (raccoon.md 9). THE RENDER CONTRACT of the raccoon: what the install's model reads off the entity, and the one
 *  hook MF-V1 fills with sound. The install (MF-I4) writes {@code RaccoonModel} and {@code RaccoonRenderer} to this; until then the
 *  animal is dark (not in {@code MoreFaunaContent.LIVE}) and has no renderer.
 *
 *  <p>{@link State} has the same names as {@code Raccoon.Pose}, which the server writes (synced as a byte); the held item rides the
 *  vanilla equipment sync, so {@code HeldMeat.Layer} sees it. Nothing here is eased: the renderer fills it each frame. */
public final class RaccoonRenderState extends LivingEntityRenderState {
    /** Every state the model draws. */
    public enum State {IDLE,WALK,RUN,SWIM,SNIFF,FEEL,STRIKE,DOUSE,EAT,ALERT,HISS,SLEEP}
    /** Every sound the raccoon makes (MF-V1 gives each an event {@code mob.raccoon.<name>}). */
    public enum Voice {CHITTER("chitter"),CHURR("churr"),HISS("hiss"),GROWL("growl"),KIT_TWITTER("kit.twitter"),HURT("hurt"),DEATH("death");
        /** The part of the event name: {@code mob.raccoon.<part>}. */
        public final String part;
        Voice(String part) {this.part=part;}
    }
    /** The animal's name in its events. */
    public static final String ANIMAL="raccoon";

    public State state=State.IDLE;
    /** 0 rest, .5 the aim, 1 the grab (the strike amount of {@code StrikeGoal.Striker}). */
    public float strike;
    /** A kit: half scale, a larger head, fainter rings. */
    public boolean kit;
    /** 0 to 1 from the UUID: puts its ear flicks and fidgets out of step with the next raccoon. */
    public float individual=.31F;
    public float climb=-1,barkGap;

    /** MF-I4. How far the pose of each {@link State} (by ordinal) is mixed in this frame, 0 to 1, summing to 1: the renderer eases
     *  them over {@code RaccoonRenderer.EASE_TICKS} so a change of state is a blend and never a snap. {@code null} means the whole
     *  pose is {@link #state} (the studio and the tests). */
    public float[] weight;

    /** MF-V1: one call per voice event the animal makes plays its event where it stands ({@link FaunaVoiceHook}); a young animal's voice is its own event. */
    public void voice(Voice voice) {FaunaVoiceHook.play(this,ANIMAL,voice.part,individual);}
}
