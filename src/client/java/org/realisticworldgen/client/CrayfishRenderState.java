package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** CRAYFISH 2.5. What the crayfish model needs of one crayfish this frame (the render contract of {@code Crayfish}). Every scalar is the value the entity would have eased to; the studio sets them outright. */
public final class CrayfishRenderState extends LivingEntityRenderState {
    /** Colour variant: the ordinal of {@code CrayfishVariant}: 0 olive, 1 rusty, 2 red, 3 blue, 4 orange, 5 ghost, 6 white river, 7 calico. Chooses the skin, never the geometry. */
    public int variant;
    /** 0..1 through ONE tail flip (eight ticks): the abdomen snaps under, the fan opens, the claws trail forward. */
    public float flip;
    /** 0..1 how far the claws-up threat display is held. */
    public float display;
    /** 0..1 how far it is hidden: low, tail tucked, claws folded before the face. */
    public float hide;
    /** 0..1 how far it has sunk into its burrow. */
    public float burrow;
    /** 0..1 how much it is foraging: claws picking at the bed and going to the mouth, alternately. */
    public float forage;
    /** A riverbed bout, with right and left contacts at ticks 10 and 30. Zero for bait. */
    public float rakeTicks;
    /** 0..1 through ONE pinch: the right claw opens, then snaps shut forward. */
    public float pinch;
    /** A number of its own, 0 to 1 (from the UUID), that puts its antennae, its claws and its step out of step with the next. */
    public float individual;
    /** Walking backwards: the same gait, reversed in time. */
    public boolean backing;
    /** In water. Out of it the legs carry the body and the claws are held higher. */
    public boolean inWater;
}
