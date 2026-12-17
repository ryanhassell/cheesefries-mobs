package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.fauna.Sturgeon;

/** MORE FAUNA MF-B17 (design/more-fauna/sturgeon.md 9). What the sturgeon model needs of one sturgeon this frame (the contract of
 *  {@link Sturgeon}), written by the renderer and read by the model (MF-I17 animates every state). The swim wave's phase comes from
 *  the base state's walk position and speed; there is no {@code Voice} (a fish has none). */
public final class SturgeonRenderState extends LivingEntityRenderState {
    /** REST, CRUISE, FORAGE, PUSH, HOLD, ROLL, BREACH, FLEE or FLOP. */
    public Sturgeon.State state=Sturgeon.State.CRUISE;
    /** 0..1 how far it has settled on the bed (eased on the client). */
    public float settled;
    /** The tilt of its back in degrees while it rolls at the surface. */
    public float roll;
    /** 0..1 through a breach: the dive and rise at the start, the leap, the side smack at the end. */
    public float breach;
    /** The SCALE attribute: small, normal, or old. */
    public float scale=1F;
    /** A number of its own, 0 to 1 (from the UUID): the rest pose is not mirror-symmetric, the phase differs from the next fish's. */
    public float individual;
}
