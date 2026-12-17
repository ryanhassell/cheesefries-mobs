package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.fauna.Ostrich;

/** LARGE FAUNA 2, LF2-B5. THE RENDER CONTRACT of the ostrich: what one ostrich needs of the entity this frame. {@link #work} is the state of the page
 *  (idle, walk, run, peck, sit_nest, tell_wings, kick, dust_roll, sleep); the studio sets every field outright. {@code walkAnimationPos},
 *  {@code walkAnimationSpeed}, {@code ageInTicks} and {@code isBaby} (the chick) are the base class's. */
public final class OstrichRenderState extends LivingEntityRenderState {
    public Ostrich.Work work=Ostrich.Work.IDLE;
    /** 0 to 1 from the UUID: puts the head turn and the peck out of step with the next ostrich. */
    public float individual=.41F;
    /** True for a cock (black body, white plumes); false for a hen (the same grid, the grey-brown palette). */
    public boolean male=true;

    /** Reads the entity. */
    public void from(Ostrich ostrich) {
        work=ostrich.work();
        individual=ostrich.individual();
        male=ostrich.male();
    }
}
