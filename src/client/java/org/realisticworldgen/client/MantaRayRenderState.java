package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.fauna.MantaRay;

/** MORE FAUNA MF-B12 (design/more-fauna/manta_ray.md 9): what the reef manta ray's model (MF-I12) needs of one animal this frame. The
 *  state is the synced byte; the model works out its own wave from it and the ticks it has been in it. The skin is a plain choice of
 *  texture (two belly-spot sets and the black morph), never geometry. */
public class MantaRayRenderState extends LivingEntityRenderState {
    /** What it is doing: idle, cruise, circle, feed, loop, rise, airborne, splash, flee, stranded. */
    public MantaRay.State state=MantaRay.State.CRUISE;
    /** Ticks it has been in that state, with the partial tick added by the renderer. */
    public float stateAge;
    /** A number of its own, 0 to 1 (from the UUID), that puts its wing beat out of step with the next manta's. */
    public float individual;
    /** Whether it is a pup (drawn at {@link MantaRay#PUP_SCALE}). */
    public boolean pup;
    public MantaRay.Skin skin=MantaRay.Skin.CHEVRON_A;

    /** MF-I12. The pose numbers of this frame ({@code MantaRayModel.PERIOD} ...), eased by the renderer from each state's row so a change
     *  of state is a blend and never a snap. {@code null} means the whole pose is {@link #state}'s row (the studio and the tests). */
    public float[] pose;
    /** MF-I12. The wing beat's phase in cycles, integrated by the renderer so a change of tempo never jumps the wing (the studio and the
     *  tests set it directly). */
    public float beat;
}
