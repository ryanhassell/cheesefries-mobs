package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;

/** R306. What the squirrel model needs of one animal this frame. */
public final class SquirrelRenderState extends LivingEntityRenderState {
    final CompanionMotion companion=new CompanionMotion();
    String coat="base";
    /** How far it is ON A TRUNK, 0 on the ground to 1 pressed to the bark. */
    public float bark;
    /** How far it is head DOWN on the trunk, which it is whenever it comes down one. */
    public float headDown;
    /** A pause to look around, check an offering, eat or strip a cone. */
    public float sit;
    /** Progress through a double sniff at a familiar player's hand. */
    public float offer;
    /** The TAIL FLICK: a jerk up and a slow settle. */
    public float flick;
    /** Where it is in a LEAP, 0 to 1, and whether it is leaping at all. */
    public float leap,leaping;
    /** How far it is DIGGING: burying a nut, or getting one back. */
    public float dig;
    /** How far it is CHEWING something held in its forepaws. */
    public float chew;
    /** How far it is IN ITS DEN, face at the opening. */
    public float den;
    /** How hard it is SCOLDING: the chatter and the tail. */
    public float scold;
    /** How hard it is CLIMBING, which is the bark's own gait. */
    public float climb;
    /** What it carries: 0 nothing, 1 an oak sapling, 2 a spruce cone. */
    public int carry;
    ItemStackRenderState seed;
    void prepareCarry(int carry) {
        this.carry=carry;
        seed=carry!=0?new ItemStackRenderState():null;
    }
    /** A number of its own, 0 to 1, so two squirrels on one tree never move alike. */
    public float individual;
}
