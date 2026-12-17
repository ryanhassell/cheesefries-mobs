package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SMALL FAUNA 2.8 (SF2-51, the install of SF2-14). What the garter snake model needs of one snake this frame (the contract of 2.8:
 *  swim, wave, coil, tongue, thrash, strike, and whether it is in water). Every scalar is the value the entity would have synced; the
 *  studio sets them outright. */
public final class GarterSnakeRenderState extends LivingEntityRenderState {
    /** 0..1 how fast it is moving: the weight of the slither (on land) or the swim (in water). */
    public float speed;
    /** True in water: the moving pose is the swim, the front third raised so the head rides clear. */
    public boolean inWater;
    /** 0..1 the undulation phase, advanced by the distance moved. */
    public float wave;
    /** 0..1 loosely coiled, basking. */
    public float coil;
    /** 0..1 how far the front third is lifted and sweeping to sample the air (the flick pose); the renderer raises it with the flick. */
    public float lift;
    /** 0..1 through a flick of the tongue. */
    public float tongue;
    /** 0..1 through the thrash of being picked up. */
    public float thrash;
    /** 0 at rest, .5 aimed (the S drawn back), 1 through the lunge. */
    public float strike;
    /** A number of its own, 0 to 1 (from the UUID), that puts its S and its wave out of step with the next. */
    public float individual;
}
