package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** R307. What the woodpecker model needs of one bird this frame. */
public final class WoodpeckerRenderState extends LivingEntityRenderState {
    /** How far it is ON THE BARK, 0 standing or flying to 1 clinging upright with its tail braced. */
    public float clung;
    /** How far it is flying. */
    public float fly;
    /** How far it is IN A HOLE, with only its head at the opening. */
    public float hole;
    /** How hard it is drumming: the head a blur against the bark. */
    public float drum;
    /** How far it is pecking -- chiselling for grubs, or cutting its hole. */
    public float peck;
    /** Where it is in a hitch up the trunk, 0 to 1. */
    public float hop;
    /** Whether a grub is in its bill. */
    public float grub;
    /** The wingbeat cycle, 0 to 1: a burst of beats and then the wings shut, which is a woodpecker's bounding flight. */
    public float beat;
    /** The strike cycle, 0 to 1: a drum's blur, a chisel's stroke. */
    public float strike;
    /** A chick, begging at the hole: how hard. */
    public float beg;
    public float retreat;
    /** Whether this one is a chick. */
    public float chick;
    /** A number of its own, 0 to 1, so two birds on one tree never move alike. */
    public float individual;
    /** R430. The take-off off the bark or a branch, from the synced flight phase. */
    public float launch;
}
