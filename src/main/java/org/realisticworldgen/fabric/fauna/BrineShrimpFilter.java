package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** SF2-23. Suspended algae are cosmetic. Use the lit surface of a shallow, still pool as their cue. */
final class BrineShrimpFilter {
    static final int DURATION=64,REST=240;
    private int left,rest=60;
    private double initialDepth;

    boolean active() {return left>0;}

    // Only request habitat on an existing column look, never while cooling down.
    boolean needsLook() {return rest==0&&left!=1;}

    boolean step(boolean safe,boolean looked,boolean suitable,double depth,int seed) {
        if(rest>0) {rest--;return false;}
        if(active()) {
            if(!safe||(looked&&!suitable)||--left==0) {
                left=0;
                rest=REST+Math.floorMod(seed,100);
            }
        } else if(safe&&looked&&suitable) {
            left=DURATION;
            initialDepth=depth;
        }
        return active();
    }

    /** Gather under the surface, then settle back to the original band before drifting away. */
    double depth() {return left<=20?initialDepth:.34;}

    static boolean pool(LevelReader level,AABB box,int y,double depth,boolean daylight) {
        if(!daylight||depth<.85||depth>2||!Double.isFinite(depth)) return false;
        int x0=(int)Math.floor(box.minX),x1=(int)Math.floor(box.maxX);
        int z0=(int)Math.floor(box.minZ),z1=(int)Math.floor(box.maxZ);
        if(!level.hasChunksAt(x0,y,z0,x1,y,z1)) return false;
        // The whole .8-wide cloud must be able to rise here, including across a block boundary.
        for(int x=x0;x<=x1;x++) for(int z=z0;z<=z1;z++) {
            var pos=new BlockPos(x,y,z);
            var state=level.getBlockState(pos);
            if(!state.is(Blocks.WATER)||!state.getFluidState().isSource()
                    ||!level.getBlockState(pos.above()).isAir()||!level.canSeeSky(pos.above())) return false;
        }
        return true;
    }
}
