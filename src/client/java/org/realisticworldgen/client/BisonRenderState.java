package org.realisticworldgen.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.realisticworldgen.fabric.fauna.Bison;
import org.realisticworldgen.fabric.mob.WallowGoal;

/** BIG FAUNA BF-B1 (2.5 step 4). THE RENDER CONTRACT of the bison: what one bison needs of the entity this frame. The behaviour card
 *  writes it and the install card (BF-I1) writes the renderer and the model that read it; there is no renderer here.
 *
 *  {@link #work} is the state of BIG-FAUNA 1.2 (idle, walk, trot, gallop, graze, wallow, ring, bellow, sleep); the studio sets every
 *  field outright, the entity eases to them ({@link #from}). {@code walkAnimationPos} and {@code walkAnimationSpeed}, {@code yRot},
 *  {@code xRot} and {@code isBaby} (the calf) are the base class's. */
public final class BisonRenderState extends LivingEntityRenderState {
    public Bison.Work work=Bison.Work.IDLE;
    /** 0 to 1 from the UUID: puts the tail swish, the head tilt and the chew out of step with the next bison. */
    public float individual=.41F;
    /** True for a bull (the heavier horns and cape; the bull is the same type at scale 1.15). */
    public boolean male;
    /** 0..1 through the wallow's roll ({@link WallowGoal#TOTAL} ticks): lie down to .19, roll to .5, kick to .75, rise. -1 when none. */
    public float wallow=-1;
    /** Weight of the last roll during an interrupted rise. Work still follows the live goal. */
    public float release;
    /** 0..1 how far the ring is closed (head low, facing out). */
    public float ring;
    public float lick,lickHeight;
    public float graze=1;
    /** Standing to asleep. Before the first tick or for a static pose, follow work directly. */
    public float recline=-1;

    /** Reads the entity: the synced state and the eased amounts, at {@code partialTick}. */
    public void from(Bison bison,float partialTick) {
        work=bison.work();
        recline=bison.recline(partialTick);
        graze=bison.graze(partialTick);
        if(work==Bison.Work.IDLE&&graze>0)work=Bison.Work.GRAZE;
        individual=bison.individual();
        male=bison.male();
        roll(bison.wallowTick(),bison.wallow,bison.riseTicks,partialTick);
        ring=bison.ringO+(bison.ring-bison.ringO)*partialTick;
        lick=bison.lick(partialTick);
        lickHeight=bison.lickHeight();
    }

    void roll(int tick,float last,int rising,float partial) {
        release=0;
        wallow=tick<0?-1:Math.min(1F,(tick+partial)/WallowGoal.TOTAL);
        if(tick>=0||last<=0)return;
        // Leave from the end of the last displayed tick. Do not replay the kick in reverse.
        int end=Math.round(last*WallowGoal.TOTAL)+1;
        int duration=Math.min(Bison.RISE_TICKS,Math.min(end,WallowGoal.TOTAL-end));
        if(rising>duration||duration<=0)return;
        float t=rising<=0?0:(rising-1+partial)/duration;
        release=1-t*t*(3-2*t);
        wallow=end/(float)WallowGoal.TOTAL;
    }
}
