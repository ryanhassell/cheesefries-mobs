package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.fauna.Pike;

/** MORE FAUNA MF-B18 (design/more-fauna/pike.md 9), extended by MF-I18. What the pike model needs of one pike this frame: the contract
 *  of {@link Pike}, which {@link PikeModel} animates. The SCALE comes through the base renderer, as the catfish's giants do. */
public final class PikeRenderState extends LivingEntityRenderState {
    /** What it is doing (swim, hover, lurk, creep, coil, strike, swallow, flee, rest, flop). */
    public Pike.Mode mode=Pike.Mode.HOVER;
    /** 0 when the prey lies to its left, 1 to its right: the side the coil's S bends toward. */
    public int coilSide;
    /** A number of its own, 0 to 1 (from the UUID): the rest's tail curl and the fins out of step with the next pike's. */
    public float individual;
    /** MF-I18. How much of each {@link Pike.Mode} (by ordinal) is drawn this frame: the renderer eases them from one mode to the next so
     *  a state is never a snap. Null (a studio frame, a test) means the one-hot of {@link #mode}. */
    public float[] weight;
    /** MF-I18. Ticks since the pike entered its current {@link #mode}: the coil's S unwinds, the jaw opens and the head shakes by it. */
    public float since;
}
