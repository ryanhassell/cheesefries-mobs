package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.HoldingEntityRenderState;

/** SMALL FAUNA 2.28 (SF2-34 look C r4, installed by SF3 install card SF2-59). What one fennec needs of the entity this frame; the studio
 *  sets every scalar outright, the entity would ease to them. The vanilla fox's own flags (sit, sleep, crouch, pounce, faceplant) are
 *  turned into the 0..1 amounts the model blends by in {@link FennecRenderer#fill}. {@code yRot} and {@code xRot} (the vanilla head
 *  turn, degrees) and {@code walkAnimationPos} and {@code walkAnimationSpeed} are the base class's. */
public final class FennecRenderState extends HoldingEntityRenderState {
    /** 0 to 1 from the UUID: puts its head tilt, its ear flicks and its glances out of step with the next fennec. */
    public float individual=.39F;
    /** 0..1 each: sitting (the haunches down, the hind legs folded forward), asleep (the curl), digging (nose down, fore legs scraping),
     *  pouncing (crouch, spring, flight, dive; see {@link #phase}), and listening (the ears swung toward a sound). */
    public float sit,sleep,dig,pounce,listen;
    /** 1 when it is moving fast enough to trot (diagonal pairs) instead of walk. */
    public float fast;
    /** 0..1 through the pounce: crouch with the rump up (to .3), the spring, the flight and the dive (to .92), the landing. */
    public float phase;
    /** True while it is asleep sunk into the sand at its den (the renderer lowers the drawing). */
    public boolean atDen;
    /** Eased lift of each folded ear when a visitor is close to waking a den sleeper. */
    public float denLeft,denRight;
}
