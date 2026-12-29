package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SMALL FAUNA 2.5 (SF-25). What the minnow model needs of one minnow this frame (the render contract of {@code Minnow}).
 *  Every scalar is the value the entity would have eased to; the studio sets them outright. */
public final class MinnowRenderState extends LivingEntityRenderState {
    /** The tail's beat, radians. The caller advances it by speed, so the model never decides how fast it swims. */
    public float beat;
    /** 0..1 how hard it is swimming: 0 holds station (the fins fan, the tail only sways), 1 is a full beat. */
    public float swim;
    /** Radians. How far the school's turn has swung this fish round, and how far it has rolled onto its flank. */
    public float turn,roll;
    /** 0..1 through ONE scatter burst (the C-start): the body bends into a C, snaps straight and the fish shoots away. 0 outside it. */
    public float scatter;
    /** A number of its own, 0 to 1 (from the UUID), that puts its fins and its beat out of step with the next. */
    public float individual;
    public float bucketSizeSample=-1;

    /** Roll past which the school-turn FLASH skin is drawn: the flank is turned to the light. */
    public static final float FLASH_ROLL=.30F;
    public boolean flashing() {return Math.abs(roll)>FLASH_ROLL;}
}
