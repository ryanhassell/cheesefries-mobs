package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** MF-B15. A quiet post gets a slow search jig, including in warm
 * water without the angler's usual prey. Never write to the hunting clocks. */
final class AnglerfishSearch {
    static final byte START=103,STOP=104;
    private static final int DURATION=32; // 24 ticks of rod travel + the bulb's lag
    private long previous,ready;
    private int quiet,left;

    byte step(LevelReader sea,long now,int id,Vec3 feet,double surface,double bed,
              AnglerfishGoals.Lure lure,boolean free) {
        boolean consecutive=now-previous==1;
        previous=now;
        if(!consecutive||!free||lure.post==null||lure.post.distanceToSqr(feet)>.5*.5
                ||lure.scans==0||lure.lastPrey==now||lure.tempted!=null||!lure.nudged.isEmpty()
                ||lure.tell.winding()||lure.lunging||lure.dark(now)||lure.sated(now)
                ||!(feet.y<=AnglerfishRules.bandTop(surface)&&feet.y>=AnglerfishRules.bandBottom(bed)))
            return interrupt();
        if(left>0) {
            if(--left>0&&!clear(sea,feet))return interrupt();
            return 0;
        }
        if(now<ready||++quiet<100+Math.floorMod(id*17,80))return 0;
        quiet=0;
        if(!clear(sea,feet))return 0;
        ready=now+180;
        left=DURATION;
        return START;
    }

    private byte interrupt() {
        quiet=0;
        if(left==0)return 0;
        left=0;
        return STOP;
    }

    private static boolean clear(LevelReader sea,Vec3 feet) {
        // The jaw pump can dip slightly below the feet even in HOVER.
        var low=BlockPos.containing(feet.add(-.5,-.03,-.5));
        var high=BlockPos.containing(feet.add(.5,.6,.5));
        if(!sea.hasChunksAt(low,high))return false;
        for(var p:BlockPos.betweenClosed(low,high))
            if(!sea.getBlockState(p).is(Blocks.WATER))return false;
        return true;
    }
}
