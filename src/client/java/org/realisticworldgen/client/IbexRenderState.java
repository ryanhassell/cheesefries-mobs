package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.Ibex;

/** R331. What the ibex model needs of one animal this frame. */
public final class IbexRenderState extends LivingEntityRenderState {
    public Ibex.Work work=Ibex.Work.STAND;
    /** How far the head is down at the salt, eased: a lick is a slow thing and a snapped head is a twitch. */
    public float lick;
    /** Escape gait weight. A directly posed model without a tick history uses the work endpoint. */
    public float climb=-1;
    public float sipTicks=-1;
    /** How far it is reared on its hind legs for the clash. */
    public float rear;
    /** How hard it was just hit, 1 on the tick the horns meet and falling away: the one number that must NOT ease
     *  in, because a recoil that faded in would land after the crack. */
    public float struck;
    /** Whether it carries the big horns -- a male's -- which is the thing a player reads at distance. */
    public boolean male;
    /** Whether it is a kid, which is not a small ibex: shorter in the face, no horns to speak of, longer in the leg
     *  for its body. */
    public boolean kid;
    /** A number of its own, 0 to 1, so a band of them on one ledge does not breathe together. */
    public float individual;
}
