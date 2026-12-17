package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.fauna.Giraffe;
import org.realisticworldgen.fabric.mob.Tell;

/** LARGE FAUNA 2 LF2-B1. THE RENDER CONTRACT of the giraffe: what one giraffe needs of the entity this frame. {@link #work} is the state of giraffe.md 9
 *  (idle, walk, gallop, browse_high, drink_splay, lookout, stoop, neck, kick, sleep); the studio sets every field outright. {@code walkAnimationPos} and
 *  {@code walkAnimationSpeed}, {@code yRot}, {@code xRot} and {@code isBaby} (the calf) are the base class's. */
public final class GiraffeRenderState extends LivingEntityRenderState {
    public Giraffe.Work work=Giraffe.Work.IDLE;
    /** 0 to 1 from the UUID: puts the tail swish, the ear flick and the nod out of step with the next giraffe. */
    public float individual=.41F;
    /** True for a bull: the same model at the entity's scale 1.08, in the bull's own skin. */
    public boolean male;
    /** A ceiling over the head: the neck is lowered under whatever else it does (walking, standing). */
    public boolean stoop;
    /** The synced kick number: 0 none, {@code 1 + ticks} while the foreleg lifts, {@code -n} with n ticks of the kick left. */
    public int kick;

    /** How far the foreleg is lifted before the kick, 0 to 1 over {@link Tell#MIN} ticks (1 through the kick). */
    public float lift() {
        if(kick<0) return 1F;
        return Tell.progress(kick,Tell.MIN);
    }
    /** How far through the kick itself, 0 to 1 (0 while only lifting). */
    public float strike() {
        if(kick>=0) return 0F;
        return 1F-(-kick)/(float)org.realisticworldgen.fabric.fauna.GiraffeKickGoal.KICK_TICKS;
    }

    /** Reads the entity. */
    public void from(Giraffe giraffe) {
        work=giraffe.work();
        individual=giraffe.individual();
        male=giraffe.male();
        stoop=giraffe.stooping();
        kick=giraffe.kickValue();
    }
}
