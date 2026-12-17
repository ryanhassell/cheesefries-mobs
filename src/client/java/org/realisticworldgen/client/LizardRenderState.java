package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SMALL FAUNA 2.18 (SF-31). What the lizard model needs of one lizard this frame (the render contract of {@code Lizard}). */
public class LizardRenderState extends LivingEntityRenderState {
    public float individual;
    /** 0..1 flat on a warm rock. */
    public float bask;
    /** The push-up phase 0..1, or -1. */
    public float bob=-1;
    /** 0..1 held stock still with the head up. */
    public float freeze;
    /** Regrowth 0..1; 0 is the stump. */
    public float tail=1;
    /** The tail is a regrown one: shorter, and drawn plain. */
    public boolean regrown;
    /** The sandy colour form (the renderer picks the sandy skin; the geometry is the same). */
    public boolean sandy;
    /** Studio: the tail-drop phase 0..1, or -1. */
    public float dropT=-1;
}
