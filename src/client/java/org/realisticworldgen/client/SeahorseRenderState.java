package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SMALL FAUNA 2.21 (SF2-56). What the seahorse model (look D) needs of one seahorse this frame: the render contract of
 *  {@code Seahorse} ({@code hold}, {@code fin}, {@code snick}, {@code skin}, {@code variant}). Every scalar is the value the entity
 *  has eased to; the studio sets them outright. The skin (variant and bright) only picks a texture, never the geometry. */
public final class SeahorseRenderState extends LivingEntityRenderState {
    /** 0..1: holding a plant by the tail (body leaned, tail wrapped round the blade, swaying with it). */
    public float hold;
    /** 0..1: swimming somewhere (leaned into it, the tail trailing, the fin at full flutter). */
    public float swim;
    /** 0..1: the snick pulse, the snout flicking up and the throat snapping. */
    public float snick;
    /** Signed angle toward a passing shrimp cloud, in radians. */
    public float snickTurn;
    /** 0..1: the dawn greeting circle with its pair (the BRIGHT skin eased in). */
    public float greet;
    /** 0..1: the dorsal fin's flutter strength. */
    public float fin;
    /** The held body's tilt in radians: the plant's own sway ({@code SeahorseRules.sway}), so the seahorse sways WITH its blade. */
    public float sway;
    /** 0..1 from the UUID: puts the sway and the flutter out of phase with the next seahorse. */
    public float individual;
    /** 0 YELLOW, 1 BROWN, 2 ORANGE (the skin file) and whether the BRIGHT tones are on. */
    public int variant;
    public boolean bright;
}
