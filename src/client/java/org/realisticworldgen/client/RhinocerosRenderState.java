package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.fauna.WhiteRhinoceros;
import org.realisticworldgen.fabric.fauna.RhinocerosPosture;
import org.realisticworldgen.fabric.mob.Tell;
import org.realisticworldgen.fabric.mob.WallowGoal;

/** LARGE FAUNA 2, LF2-B2. THE RENDER CONTRACT of the white rhinoceros: what one rhinoceros needs of the entity this frame. {@link #work} is the state of the
 *  page (idle, walk, trot, graze, wallow, tell, charge, lost, sleep, drink); the studio sets every field outright. {@code walkAnimationPos} and
 *  {@code walkAnimationSpeed}, {@code yRot}, {@code xRot} and {@code isBaby} (the calf) are the base class's. */
public final class RhinocerosRenderState extends LivingEntityRenderState {
    public WhiteRhinoceros.Work work=WhiteRhinoceros.Work.IDLE;
    /** 0 to 1 from the UUID: puts the ear swivel, the tail and the head turn out of step with the next rhinoceros. */
    public float individual=.41F;
    /** 0..1 through the wallow's roll ({@link WallowGoal#TOTAL} ticks): lie down to .2, roll to .8, rise. -1 when none. */
    public float wallow=-1;
    /** Ticks the tell has shown, with the partial tick (0 to {@link Tell#STANDARD}); 0 when none. */
    public float tell;
    /** Time since the calf called and the signed turn towards the other animal, in degrees. */
    public float call=-1,callTurn;

    // Untracked previews still choose the finished pose directly from work.
    public float rest=-1,graze=-1,drink=-1;
    public WhiteRhinoceros.Work stride;
    public void sample(RhinocerosPosture pose,float partial) {
        if(pose==null||!pose.started()) {rest=graze=drink=-1;stride=null;return;}
        stride=switch(work) {
            case SLEEP,GRAZE,DRINK -> pose.stride();
            default -> null;
        };
        rest=pose.rest(partial);
        graze=pose.graze(partial);
        drink=pose.drink(partial);
    }

    /** Reads the entity: the synced state, at {@code partialTick}. */
    public void from(WhiteRhinoceros rhino,float partialTick) {
        work=rhino.work();
        sample(rhino.posture(),partialTick);
        individual=rhino.individual();
        int tick=rhino.wallowTick();
        wallow=tick<0?-1:Math.min(1F,(tick+partialTick)/(float)WallowGoal.TOTAL);
        int sync=rhino.tellSync();
        tell=Tell.winding(sync)?Tell.ticks(sync)+partialTick:0F;
        call=rhino.callTicks(partialTick);
        callTurn=rhino.callTurn();
    }
}
