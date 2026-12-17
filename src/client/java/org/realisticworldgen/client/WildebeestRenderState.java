package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.fauna.Wildebeest;

/** LARGE FAUNA 2, LF2-B3. THE RENDER CONTRACT of the wildebeest: what the install's model reads off the entity. {@link Pose} mirrors
 *  {@link Wildebeest.Work} one for one (idle, walk, canter, gallop, graze, mill, plunge, swim, bolt, sleep). Nothing here is eased: the renderer
 *  fills it each frame; {@code walkAnimationPos}, {@code walkAnimationSpeed}, {@code ageInTicks} and {@code isBaby} (the calf) are the base class's. */
public final class WildebeestRenderState extends LivingEntityRenderState {
    public enum Pose {IDLE,WALK,CANTER,GALLOP,GRAZE,MILL,PLUNGE,SWIM,BOLT,SLEEP}

    public Pose pose=Pose.IDLE;
    /** 0 to 1 from the UUID: puts the breath, the ear flick and the stride out of step with the next wildebeest. */
    public float individual=.37F;
    /** 0 to 1 through the plunge ({@link Wildebeest#PLUNGE_TICKS} ticks): the gallop, the leap, the front drops into the water, the swim. */
    public float plungePhase;

    /** Reads the entity: the synced state, at the frame. */
    public void from(Wildebeest wildebeest,float partialTick) {
        pose=Pose.valueOf(wildebeest.work().name());
        individual=wildebeest.individual();
        plungePhase=pose==Pose.PLUNGE?Math.min(1F,(wildebeest.plungeTicks()+partialTick)/Wildebeest.PLUNGE_TICKS):0F;
    }
}
