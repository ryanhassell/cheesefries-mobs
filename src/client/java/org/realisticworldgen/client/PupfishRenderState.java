package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SMALL FAUNA 2.27 (SF2-58). What the desert pupfish model (look B) needs of one pupfish this frame; every scalar is the value the
 *  entity will have eased to (the design's contract: {@code skin}, {@code male}, {@code dart}, {@code pick}), the studio sets them
 *  outright. The SKIN (blue male or dull) is not here: it is a texture ({@link PupfishModel#TEXTURE_BLUE},
 *  {@link PupfishModel#TEXTURE_DULL}) chosen by the renderer from the entity's {@code skin}; both share one UV layout. */
public final class PupfishRenderState extends LivingEntityRenderState {
    /** The tail's beat, radians. The caller advances it by speed, so the model never decides how fast it swims. */
    public float beat;
    /** 0..1 how hard it is swimming: 0 holds station (fins fan, tail only sways), 1 is a full beat. */
    public float swim;
    /** 0..1 through ONE territorial dart: coil, snap, chase, brake. 0 = not darting. */
    public float dart;
    /** 0..1 how far the fish has tipped nose-down over the bed, and 0..1 the depth of the current peck on it. */
    public float pick,peck;
    /** 0..1 through ONE scatter burst (the C-start): the body bends into a C, snaps straight and the fish shoots away. */
    public float scatter;
    /** A number of its own, 0 to 1 (from the UUID), that puts its fins and its beat out of step with the next. */
    public float individual;
    /** The BLUE male skin (a territorial male in the warm season); false is the DULL skin. Set by {@link PupfishRenderer}. */
    public boolean blue;
}
