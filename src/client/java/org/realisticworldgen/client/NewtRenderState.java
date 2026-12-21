package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SMALL FAUNA 2.16 (SF-32). What one newt needs of the entity this frame; the studio sets every scalar outright, the entity
 *  would ease to them. The ADULT/EFT choice is the skin, never the geometry, so it is not here. */
public final class NewtRenderState extends LivingEntityRenderState {
    public float biteTicks=-1;
    /** Eft tucked against a log, 0..1. */
    public float tuck;
    /** 0..1 round ONE stride (the contract's {@code walk}); the diagonal pairs are half a cycle apart. */
    public float stride;
    /** 0..1 how much it is walking; 0 is standing or resting. */
    public float moving;
    /** 0 on land, 1 walking the pond bed (smaller strides, a trailing tail, the head down). */
    public float bed;
    /** The swim up to breathe: true through one rise, and {@code rise} runs 0..1 through it (kick off, climb, gulp, dive). */
    public boolean rising;
    public float rise;
    /** A number of its own, 0 to 1 (from the UUID), that puts its head, tail and breath out of step with the next. */
    public float individual;
    /** The EFT stage (the land-going young, bright orange): the renderer picks the eft skin; the geometry is the same. */
    public boolean eft;
}
