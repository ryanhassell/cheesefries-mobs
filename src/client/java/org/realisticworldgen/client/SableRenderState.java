package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** SMALL FAUNA 2.20 (SF-32). What the sable model needs of one sable this frame (the contract SF-20 moves to the client
 *  source set): the design's stand, climb, curl, kit, run (the inherited walk position) and tailPuff, plus descend (the
 *  climb head first), chase and eat. Every scalar is the value the entity would have eased to. */
public final class SableRenderState extends LivingEntityRenderState {
    final CompanionMotion companion=new CompanionMotion();
    /** 0..1 sat up on its hind legs to look. */
    public float stand;
    /** Focus on a seasonal food store during a stand. */
    public float scent;
    /** 0..1 on bark, belly to the trunk, head up. */
    public float climb;
    /** 0..1 of the climb that is going DOWN head first (only with climb). */
    public float descend;
    /** 0..1 curled in the den, tail over the nose. */
    public float curl;
    /** 0..1 flat out after prey: the fast bound, head low, tail streamed. */
    public float chase;
    /** 0..1 crouched over food. */
    public float eat;
    /** 0..1 the tail bristled. */
    public float tailPuff;
    /** 0..1 through whatever cycle a state loops (the bite of the eat, the cadence of the climb). */
    public float phase;
    /** A baby (the renderer scales it .5; the model gives it the bigger head ratio). */
    public boolean kit;
    /** A number of its own, 0 to 1, from the UUID. */
    public float individual;
}
