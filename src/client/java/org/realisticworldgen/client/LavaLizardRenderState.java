package org.realisticworldgen.client;

/** VOLCANIC UNDERWORLD, VU-F3. What the lava lizard model needs of one lava lizard this frame: everything the SF lizard's
 *  {@link LizardRenderState} carries (bask, freeze, the dart's walk position and speed, the tail), plus the sex (the renderer
 *  picks the male or the female skin; the geometry is the same) and the DISPLAY: the push-up phase 0..1, or -1 when it is not
 *  displaying. The inherited {@code bob} (the SF lizard's gentler push-up) stays at -1 and is not used. */
public class LavaLizardRenderState extends LizardRenderState {
    /** Male: black and yellow chevrons. Female: an orange-red throat. */
    public boolean male=true;
    /** The colour variant (the synced ordinal of {@code LavaLizard.Look}: 0 basalt, 1 ash, 2 obsidian). */
    public int look=0;
    /** The push-up display phase 0..1 (four push-ups across it), or -1 when it is off. */
    public float display=-1;
}
