package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** VU-F2. What the cave woodrat model needs of one rat this frame. */
public final class CaveWoodratRenderState extends LivingEntityRenderState {
    WoodratPile pile;
    /** 0 to 1, how far into the ALARM pose it is: head up, ears forward, the hind feet free to drum. */
    public float alert;
    /** 0 to 1 round the drum loop (six beats of a hind foot a loop). Read only while {@link #alert} is up. */
    public float drumPhase;
    /** 0 to 1, how much it is carrying in its mouth: the trinket part shows, the head lifts, the tail comes up. */
    public float carry;
    /** Time since arrival with a newly traded trinket, or -1 outside the gesture. */
    public float denTap=-1;
    /** A number of its own, 0 to 1, that puts its breath, ears and tail out of step with the rest. */
    public float individual;
    /** The colour variant's ordinal ({@code CaveWoodratVariant}); picks the skin. */
    public int variant;
}
