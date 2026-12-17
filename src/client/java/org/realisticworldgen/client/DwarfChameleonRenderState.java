package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SMALL FAUNA 2.31 (SF2-38 look A, installed by SF2-61). What the model needs of one Cape dwarf chameleon this frame; the studio sets
 *  every scalar outright, the entity eases to them. The colour state is the SKIN (a whole-texture swap), never geometry, but it is
 *  carried here so the renderer picks the skin from the state alone. */
public final class DwarfChameleonRenderState extends LivingEntityRenderState {
    /** A number of its own, 0 to 1, that puts its scan and its tail out of step with the rest. */
    public float individual;
    /** 1 gripping a perch: lower on its feet, the tail wound tight. */
    public float perch;
    /** 0 to 1 how far the tongue is out. */
    public float tongue;
    /** 1 in a display: the body flattened sideways and swayed. */
    public float puff;
    /** -1 to 1, the display's sway. */
    public float sway;
    /** 1 in the stress turn: the body yawed away, the head round on the threat. */
    public float hide;
    /** 1 asleep: low, head down, tail tight. */
    public float sleep;
    /** 1 hissing. */
    public float hiss;
    /** 0..3, the colour state ({@code DwarfChameleon.Skin}): calm, display, dark, pale. */
    public int skin;
}
