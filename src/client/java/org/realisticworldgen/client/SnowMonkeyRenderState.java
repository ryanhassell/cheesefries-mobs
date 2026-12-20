package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SMALL FAUNA 2.33 (SF2-39 look B, installed by SF2-61). What the model needs of one snow monkey this frame; the studio sets every
 *  scalar outright, the entity eases to them. A juvenile is {@link #isBaby} (inherited): scaled .6 by the renderer, with a bigger head. */
public final class SnowMonkeyRenderState extends LivingEntityRenderState {
    /** 0 to 1 from the UUID: puts its glances, its breath and its ear flicks out of step with the troop. */
    public float individual;
    /** 0..1 how far it is sat down (bathing, grooming or huddling; eased by the entity). */
    public float sit;
    /** 0..1 sat chest-deep in the spring: the eyes half closed under the lid. */
    public float bathe;
    /** 0..1 the white cap on head and shoulders. */
    public float snow;
    /** 1 to 0 through a shake of the snow off (0 = not shaking). */
    public float shake;
    /** 0..1 through a grooming bout, and whether one is going on. */
    public float groom;
    public boolean grooming;
    /** Pulled into a ball against the cold. */
    public boolean huddle;
    /** 0..1 shared rest with an adult or juvenile, eased separately from the troop huddle. */
    public float warmth;
    /** The troop alarm is up: head high, tail cocked, barking. */
    public boolean alarm;
    /** 0..1 the size of the snowball in a juvenile's hands (0 none). */
    public float snowball;
}
