package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** R362, R435, pkg/penguin2. What the penguin model needs of one bird this frame. */
public final class PenguinRenderState extends LivingEntityRenderState {
    /** How UPRIGHT it is, 1 standing vertical on the ice to 0 laid out flat. A penguin is the only bird in this mod
     *  whose body is a column rather than a beam, and this number is that. */
    public float upright;
    /** How far it is ON ITS BELLY, tobogganing: flat, flippers back, feet trailing. Its own number rather than one
     *  minus {@link #upright}, because a swimming penguin is also not upright and looks nothing like a sliding one. */
    public float belly;
    /** The flipper stroke's phase. A penguin's flipper is a wing and it beats; it does not paddle. */
    public float beat;
    /** How wet it is: 0 on the ice, 1 in the water. */
    public float wet;
    /** A brief shake after coming ashore, zero outside the bout. */
    public float drying;
    /** HOW FAR OUT OF THE WATER IT IS ON A PORPOISE, 0 swimming to 1 clear of the surface. */
    public float arc;
    /** How far it is settled onto its clutch, down on a scrape of pebbles (the Adelie). */
    public float brood;
    /** WHETHER THERE IS A PEBBLE IN ITS BILL, eased so it appears and goes rather than blinking (R362). */
    public float pebble;
    /** How steeply it is diving, 0 level to 1 going down hard after something below it. */
    public float dive;
    /** How far through a HOP OUT of the water it is: 0 not hopping, then its own clock to 1 as it lands. */
    public float hop;
    /** How far into a HUDDLE it is -- or, for a chick, into the creche, which is the same press of bodies. */
    public float huddle;
    /** How far into the ECSTATIC DISPLAY, and where in it ({@link #callPhase}, 0 to 1). */
    public float call,callPhase;
    /** An emperor ON ITS HEELS over what it carries on its feet -- the egg, or a chick too small to stand on the ice --
     *  and whether the egg is there to draw. */
    public float pouch,egg;
    /** A CHICK begging at a parent's bill, and a chick pressed down small against or under a parent. */
    public float beg,shelter;
    /** How grown a chick is, 0 hatched to 1 ready to go: it is drawn from small to near its parent's size. */
    public float growth;
    /** A number of its own, 0 to 1, so a colony of a score never shifts as one body. */
    public float individual;
}
