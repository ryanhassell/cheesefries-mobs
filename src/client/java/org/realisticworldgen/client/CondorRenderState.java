package org.realisticworldgen.client;

import org.realisticworldgen.fabric.fauna.BigFaunaCall;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** BIG FAUNA BF-B9 (2.5 item 4). THE RENDER CONTRACT of the Andean condor: what the install's model reads off the entity, and the one hook
 *  BF-V fills with sound. The install (BF-I9) wrote {@link CondorModel} and {@link CondorRenderer} to this, on the woodpecker's rig
 *  ({@code WoodpeckerModel} / {@code BirdBody}).
 *
 *  <p>{@link Pose} is every state of the design (1.10). The server decides the air ones ({@link org.realisticworldgen.fabric.fauna.Condor.Work}:
 *  hop, take-off, flap, glide, ridge and thermal soar), the base perch bird the ground ones ({@code perched}, {@code perchAct}: idle,
 *  preen), and the client adds walk from the speed, land from the base's descent phase and feed from the synced {@code doing}. Nothing here
 *  is eased: the renderer fills it each frame (the base's {@code motion} already eases the take-off and the landing). */
public final class CondorRenderState extends LivingEntityRenderState {
    /** Every state the model draws. SOAR is a held glide with the fingers spread; {@link #bank} says how far it leans. */
    public enum Pose {PERCH,IDLE,WALK,HOP,TAKE_OFF,FLAP,GLIDE,SOAR,LAND,FEED,PREEN}
    public enum Voice {HISS,CLACK,WHOOSH}

    public Pose pose=Pose.PERCH;
    /** 0 to 1 from the UUID: puts its ruff shrugs and head turns out of step with the next condor. */
    public float individual=.41F;
    /** -1 to 1: the bank of the wings in a soar (negative left). */
    public float bank;
    /** 0 to 1: the head down at the meat (a feed). */
    public float feed;
    /** 0 to 1 through a take-off (the base's {@code motion.launch}). */
    public float launch;
    /** 0 to 1 through an arrival (the base's {@code motion.land}): rising while it comes down, falling again once it has touched. */
    public float land;
    /** Whether it is still in the air (the base's flight phase is not GROUNDED): in a LAND pose, which end of the arrival it is at. */
    public boolean aloft;
    /** 0 to 1 since touchdown (the base's {@code motion.ground}): once it is down, how far the settled pose has taken over from the arrival; 1 when it never flew. */
    public float ground=1F;
    /** The value {@code land} had when it touched down (the base's {@code motion.touchdown}): where the arrival's aloft end is held while the settled pose takes over; 1 when it never flew. */
    public float touchdown=1F;
    /** 0 to 1 through a preen bout, -1 when it is not preening. */
    public float preen=-1F;
    /** Time through a grounded morning wing stretch, zero outside it. */
    public float sun;

    public void voice(Voice voice) {
        BigFaunaCall call=switch(voice) {
            case HISS -> BigFaunaCall.ANDEAN_CONDOR_HISS;
            case CLACK -> BigFaunaCall.ANDEAN_CONDOR_CLACK;
            case WHOOSH -> BigFaunaCall.ANDEAN_CONDOR_WHOOSH;
        };
        FaunaVoiceHook.play(this,call,individual);
    }
}
