package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** MORE FAUNA MF-B9 (rock_hyrax.md 9). THE RENDER CONTRACT of the rock hyrax: what the install's model (MF-I9) reads off the entity,
 *  and the one hook MF-V2 fills with sound. Until the install there is no renderer: the animal is dark ({@code MoreFaunaContent.live}).
 *
 *  <p>{@link Pose} is every state of the design: the server decides the ones it can ({@link org.realisticworldgen.fabric.fauna.RockHyrax.Work})
 *  and the client adds the walk, the scurry and the hop from the speed and the climb. Nothing here is eased: the renderer fills it
 *  each frame. */
public final class RockHyraxRenderState extends LivingEntityRenderState {
    /** Every state the model draws. */
    public enum Pose {IDLE,WALK,SCURRY,HOP,FEED,BASK,SENTRY,ALARM,SHELTER,SLEEP,SING,SHADE}
    /** Every sound the hyrax makes (MF-V2 gives each an event). */
    public enum Voice {ALARM("alarm"),TWITTER("twitter"),SONG("song"),YOUNG_SQUEAK("young.squeak"),HURT("hurt");
        /** The part of the event name: {@code mob.rock_hyrax.<part>}. */
        public final String part;
        Voice(String part) {this.part=part;}
    }
    /** The animal's name in its events. */
    public static final String ANIMAL="rock_hyrax";

    public Pose pose=Pose.IDLE;
    /** 0 to 1: the dorsal hair raised (flat at rest, part raised in SENTRY, full in ALARM and SING). */
    public float flare;
    public boolean male;
    /** 0 to 1 from the UUID: puts its breath, ear flicks and glances out of step with the next hyrax. */
    public float individual=.31F;

    /** MF-I9. How much of each {@link Pose} is shown, by ordinal, summing to 1: the renderer eases these from the entity's pose over a few
     *  ticks (the model is shared by every hyrax, so the easing lives in the renderer), and the model blends the poses by them. */
    public final float[] weight=new float[Pose.values().length];
    /** MF-I9. 0 to 1 through a hop (HOP only): 0 to .3 the crouch and spring, .3 to .8 in the air, .8 to 1 the landing. */
    public float hop;

    public RockHyraxRenderState() {set(Pose.IDLE);}

    /** All of the weight on one pose. */
    public void set(Pose p) {
        java.util.Arrays.fill(weight,0F);
        weight[p.ordinal()]=1F;
        pose=p;
    }

    /** MF-V2: one call per voice event the animal makes plays its event where it stands ({@link FaunaVoiceHook}); a young animal's voice is its own event. */
    public void voice(Voice voice) {FaunaVoiceHook.play(this,ANIMAL,voice.part,individual);}
}
