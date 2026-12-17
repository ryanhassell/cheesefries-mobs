package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.fauna.Hagfish;

/** MORE FAUNA MF-B14 (hagfish.md 9). What the hagfish model needs of one hagfish this frame (the render contract of
 *  {@code fabric.fauna.Hagfish}); the behaviour card writes every field, the install card (MF-I14) draws them. No renderer here. */
public final class HagfishRenderState extends LivingEntityRenderState {
    /** What it is doing: lying, buried, swimming, feeding, the shudder of a burst, tying the knot, fleeing, flopping. */
    public Hagfish.Pose pose=Hagfish.Pose.LIE;
    /** 0..1 how far it is under the bed (eased over 40 ticks): only the head and at most one unit of the first link show. */
    public float buried;
    /** 0..1 the knot's crossing, tail to head; feeding holds .6 to .8 as the brace. */
    public float knot;
    /** 0..1 through a bite (the gather goal's phase). */
    public float bite;
    /** The body wave's phase, radians. */
    public float wave;
    /** 0..1 from the UUID: puts one hagfish out of step with the next. */
    public float individual=.37F;
    /** MF-I14. The pose it came from and how far the change to {@link #pose} has run, 0 to 1 over {@code HagfishModel.EASE_TICKS}
     *  (the renderer keeps them between frames); the model mixes the two poses so a change is never a snap. */
    public Hagfish.Pose prior=Hagfish.Pose.LIE;
    public float blend=1F;
}
