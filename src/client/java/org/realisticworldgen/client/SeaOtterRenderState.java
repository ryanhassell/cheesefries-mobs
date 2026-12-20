package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** R296, fourth pass. What the sea otter model needs of one otter this frame. Every scalar here is EASED on the entity
 *  (or, for the studio, set by hand), so any two states cross-fade and no part of the animal can jump between frames. */
public final class SeaOtterRenderState extends LivingEntityRenderState {
    String coat="base";
    /** 0 belly down to 1 on its back. Rolling over is this easing, about the barrel's own long axis. */
    public float back;
    /** Which way it rolls over, +1 or -1, its own for life, so a raft does not all roll the same way. */
    public float rollSide=1;
    /** Eased reach toward a floating partner. At yaw zero, +1 reaches toward world +X and -1 toward -X. */
    public float raftSide;
    /** 0 in the water to 1 out of it. */
    public float land;
    /** How hard it is working the water, 0 to 1 (its speed as a share of its working speed), and the accumulated phase
     *  of its stroke in radians -- a phase that is ADDED to, so a speed change never makes the flippers jump. */
    public float effort,stroke;
    /** Its pitch, radians, positive nose down, and how hard it is turning, -1 to 1. */
    public float pitch,turn;
    /** Working the rock on the floor, 0 to 1. */
    public float forage;
    /** A bout of grooming, 0 to 1, and how far through the bout it is, 0 to 1 (the server's phase). */
    public float groom,groomPhase;
    /** A carrier and the pup across its chest share a grooming bout and its phase. */
    public float pupCare,carePhase;
    /** Cracking a shell on the stone on its chest, 0 to 1; the blow, 1 the moment it lands and falling away; and how many
     *  blows it has struck, so the paws turn the shell between them. */
    public float crack,strike;
    public int blows;
    /** Eating out of its paws (an urchin, a crab, an opened clam), 0 to 1. */
    public float eat;
    /** Wrapping itself in a frond, 0 to 1 (the roll into the kelp), asleep, 0 to 1, and how far the frond is round it. */
    public float wrapping,sleep,wrap;
    /** Head up and still, looking for what it heard: an orca. */
    public float alarm;
    /** Hauled out and lying on a rock, 0 to 1, and the shake that wrings its coat out as it leaves the water. */
    public float haul,shake;
    /** What it holds in its paws: 0 nothing, 1 a clam, 2 an urchin, 3 a crab. */
    public int prey;
    /** Whether it has its own stone, and how far the stone is out of the pouch under its arm and on its chest. */
    public boolean stone;
    public float stoneOut;
    /** A pup riding its mother's chest; a mother with one on hers. */
    public boolean riding,carrying;
    /** A number of its own, 0 to 1, that puts its breath, its blink and its paws out of step with the rest of the raft. */
    public float individual;
}
