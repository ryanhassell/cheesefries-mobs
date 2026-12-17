package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SMALL FAUNA 2.32 (SF2-37 look A r2, installed by SF3 install card SF2-60). What one pebble toad needs of the entity this frame; the
 *  studio sets every scalar outright, the entity would ease to them. {@code walkAnimationPos} and {@code walkAnimationSpeed} (the
 *  vanilla fields) carry the toad's own gait: the distance it has walked in model units and how much of a walk it is doing. */
public final class PebbleToadRenderState extends LivingEntityRenderState {
    /** 0..1 how far it is curled into a ball. */
    public float ball;
    /** Radians about the ball's centre, the rolling (positive rolls it forward). */
    public float roll;
    /** Model units it is thrown clear of the ground by a bounce (the entity bounces for real, so this is the studio's alone). */
    public float hop;
    /** 0..1 through ONE peep call (three throat pulses). */
    public float peep;
    /** 0 to 1 from the UUID: puts its glances, its breath and its shuffles out of step with the next toad. */
    public float individual;
}
