package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;

/** R304, R334. What the brown bear's model needs of one animal this frame.
 *
 *  Every field here is a BEHAVIOUR, eased on the entity so that nothing switches on -- except {@link #swipe}, which is
 *  the fast thing and is the server's own phase through the stroke, so the paw lands on the same tick on both sides as
 *  the fish is taken, and {@link #phase}, the server's clock through whatever piece of work is running, which the rub,
 *  the rake and the cubs' wrestling put their beats on. */
public final class BrownBearRenderState extends LivingEntityRenderState {
    /** How fat it is, 0 to 1. R304's "coming out thin in spring", drawn: the body is narrower thin and fills out fat. */
    public float fat;
    /** How far it is up on its hind legs, 0 to 1: the threat and the reach for a nest. */
    public float rear;
    /** Up on its hind legs with its nose in the air, working out a scent. */
    public float sniff;
    /** Where it is in one swipe, 0 to 1. Not eased: the server's phase, so the paw hits the water as the fish is taken. */
    public float swipe;
    /** Head down and still over the shallows, watching the water. */
    public float fish;
    /** Head down on the ground, cropping: grass, sedge, ferns and roots. */
    public float graze;
    /** Head in a bush, working it side to side for berries. */
    public float browse;
    /** Head down at a piece of meat or in a torn nest, working at it. */
    public float feed;
    /** Reared facing a trunk, raking it with both forepaws. */
    public float mark;
    /** Reared with its back to a trunk, working itself up and down the bark. */
    public float rub;
    /** Near face of the adjacent trunk and its sideways offset, in model units. */
    public float treeDistance=8F,treeSide;
    public boolean black;
    /** Lying up in its day bed. */
    public float rest;
    /** Curled in the den, and nothing moving but the breath. */
    public float sleep;
    /** Weight of the nose-led approach and phases of the two one-shot wakes. */
    public float denWalk,groggy,denCharge;
    /** Wild cubs wrestle. An invited companion plays in place. */
    public float play;
    public boolean stickPlay;
    /** One head-to-tail shake after washing in open water, zero when dry. */
    public float shoreShake;
    /** The cub's head-up call, timed to the existing hurt event. */
    public float bawl;
    /** Feeding on a salmon (the one it carries): the model draws the fish only then, pinned under a paw or held at the mouth. */
    public boolean salmon;
    /** The honey is independent of the current activity and coat, including closed eyes. */
    public boolean honeyed,berryFace,honeyPaws,berryPaws;
    public int coatVariant;
    public boolean climbing,eatingComb,raiding;
    /** Progress through one actual sting during a raid. Zero when undisturbed. */
    public float raidSting;
    /** Normalized server meal time, including settling back and getting up. */
    public float combProgress;
    public ItemStackRenderState comb;
    /** A carried cub sits in the owner's frame, even while the owner runs. */
    public boolean onShoulder;
    /** The server's clock through the current piece of work, 0 to 1. */
    public float phase;
    /** A number of its own, 0 to 1, so two bears never breathe or flick an ear together. */
    public float individual;
}
