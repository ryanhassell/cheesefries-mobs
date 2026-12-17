package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SMALL FAUNA 2.8 (SF-27). What the bluegill model needs of one bluegill this frame (the contract of {@link
 *  org.realisticworldgen.fabric.fauna.Bluegill}): how hard it swims, its flee burst, the nest-fanning posture and the tail
 *  sweep inside it, the guard, the number of its own and its sex (which picks the skin). {@link BluegillRenderer#fill} is the
 *  whole mapping. */
public final class BluegillRenderState extends LivingEntityRenderState {
    /** 0..1 how fast it swims: 0 hovering on its pectorals, 1 a steady cruise. */
    public float swim;
    /** 0..1 the flee burst after a hit: swims hard whatever else it is doing. */
    public float flee;
    /** 0..1 the nest-fanning posture, eased: nose down over the bed, the whole fish riding up so it stays on its box. */
    public float fanning;
    /** 0..1 the tail sweep phase inside the posture (12 ticks of every 40); 0 between sweeps. */
    public float fan;
    /** 0..1 guarding, eased: the dart at an intruder, every fin up, the ear flaps flared. */
    public float guard;
    /** A number of its own, 0 to 1 (from the UUID), that puts its fins and its tail out of step with the next. */
    public float individual;
    /** A male (the bright breast skin) or a female (the gold one). */
    public boolean male;
}
