package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.fauna.Wildebeest;

/** LARGE FAUNA 2, LF2-B3. THE RENDER CONTRACT of the wildebeest: what the install's model reads off the entity. {@link Pose} mirrors
 *  {@link Wildebeest.Work} one for one. While lifting from grass or water the last pose blends into idle. The renderer
 *  fills it each frame; {@code walkAnimationPos}, {@code walkAnimationSpeed}, {@code ageInTicks} and {@code isBaby} (the calf) are the base class's. */
public final class WildebeestRenderState extends LivingEntityRenderState {
    public enum Pose {IDLE,WALK,CANTER,GALLOP,GRAZE,MILL,PLUNGE,SWIM,BOLT,SLEEP,DRINK}

    public Pose pose=Pose.IDLE;
    public float dip=1;
    /** 0 to 1 from the UUID: puts the breath, the ear flick and the stride out of step with the next wildebeest. */
    public float individual=.37F;
    /** 0 to 1 through the plunge ({@link Wildebeest#PLUNGE_TICKS} ticks): the gallop, the leap, the front drops into the water, the swim. */
    public float plungePhase;
    public float grunt;

    /** Reads the entity: the synced state, at the frame. */
    public void from(Wildebeest wildebeest,float partialTick) {
        dip=wildebeest.dip(partialTick);
        var work=wildebeest.work();
        pose=Pose.valueOf((work==Wildebeest.Work.IDLE&&dip>0?wildebeest.lastDip():work).name());
        individual=wildebeest.individual();
        grunt=pose==Pose.MILL?wildebeest.bankGrunt(partialTick):0;
        plungePhase=pose==Pose.PLUNGE?Math.min(1F,(wildebeest.plungeTicks()+partialTick)/Wildebeest.PLUNGE_TICKS):0F;
    }
}
