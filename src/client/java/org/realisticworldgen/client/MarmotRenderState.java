package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.fauna.Marmot;

/** PF-D1c. THE RENDER CONTRACT of the marmot: what one marmot needs of the entity this frame. {@link #work} is the server's state; {@link #stand} (0 to 1) is the rise
 *  onto its haunches, EASED by the renderer from that state (the model is shared by every marmot); {@link #sink} is how far under the ground it is. The walk and the bolt
 *  are read from {@code walkAnimationSpeed}, and a pup's {@code walkAnimationPos} is divided by vanilla's baby scale in the model ({@link BabyWalk}). */
public final class MarmotRenderState extends LivingEntityRenderState {
    public Marmot.Work work=Marmot.Work.IDLE;
    public float stand,sink,warningAge,dustAge;
    /** 0 to 1 from the UUID: puts its breath, ear flick and glance out of step with the next marmot. */
    public float individual=.37F;

    public void from(Marmot marmot,float stand) {
        work=marmot.work();
        warningAge=marmot.warningAge(ageInTicks);
        dustAge=marmot.dustAge(ageInTicks);
        sink=marmot.sink();
        individual=marmot.individual();
        this.stand=stand;
    }
}
