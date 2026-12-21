package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SF2-50. What the robin model needs of one bird this frame: the woodpecker's contract ({@link WoodpeckerRenderState}) with the
 *  robin's own acts (the cock of the stop, the worm pull, the song) and no bark or hole. Every field is 0 to 1 and already eased
 *  by {@link RobinRenderer}; the studio fills the same fields by hand. */
public final class RobinRenderState extends LivingEntityRenderState {
    /** How far it is in the air, 0 on the ground to 1 flying. */
    public float fly;
    /** The take-off, 0 to 1 over its fourteen ticks (0 at every other time): the crouch, the spring, the first strokes. */
    public float launch;
    /** The landing: 0 to 1 through the cup, the brake and the feet coming forward last. */
    public float land;
    /** How hard it is working to gain height. */
    public float climb;
    /** The head cocked to one eye (the stop of the run-stop). */
    public float cock;
    /** The tug of the worm in its bill (a tug is 0 to 1 to 0, three to a pull). */
    public float pull;
    /** Held through all three tugs, so the lunge and the worm stay up in the gap between them. */
    public float pulling;
    /** From a successful catch until the parent feeds the nestlings. */
    public boolean carrying;
    /** Singing from a perch or in a display: the bill open in bursts, the throat pulsing. */
    public float sing;
    /** The cold-weather fruit display is timed separately from a downward peck. */
    public float berryTicks=-1;
    /** A peck at the ground. */
    public float peck;
    /** The routine acts, each as a bout envelope 0 to 1 to 0. */
    public float preen,drink,stretch;
    /** Time since the start of a post-rain shake, negative while dry or busy. */
    public float shakeTicks=-1;
    /** Sitting on eggs, or a nestling's alarm crouch. */
    public float crouch;
    /** A chick, begging at the mouth of the hollow: how hard. */
    public float beg;
    /** Whether this one is a chick (drawn at baby scale with the head scaled up). */
    public float chick;
    /** A number of its own, 0 to 1, so two birds in one meadow never move alike. */
    public float individual;
}
