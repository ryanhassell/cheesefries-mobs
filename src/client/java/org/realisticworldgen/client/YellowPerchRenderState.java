package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SMALL FAUNA 2.7 (SF-27). What the yellow perch model needs of one perch this frame: the entity's eased night rest and
 *  spiny-dorsal raise, its flee burst, how hard it is swimming and the number of its own. {@link YellowPerchRenderer#fill} is
 *  the whole mapping. */
public final class YellowPerchRenderState extends LivingEntityRenderState {
    /** 0..1 night rest on the bed: settled low, pectorals propping, tail near still, the spiny dorsal laid down. */
    public float rest;
    /** 0..1 the spiny dorsal raised (alarm): every spine up and spread, pectorals flared. */
    public float dorsal;
    /** 0..1 the flee burst (the same alarm, a little quicker to rise): the tail beats hard even with the spines up. */
    public float flee;
    /** 0..1 how hard it is swimming: 0 hanging in the water, 1 a school's steady cruise. */
    public float speed;
    /** A number of its own, 0 to 1 (from the UUID), that puts its tail, its fins and its gills out of step with the next. */
    public float individual;
}
