package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Twice a second the shoal's counterlight reading also sets a swimming depth.
 * A missing target leaves ordinary schooling, floor and roof avoidance in charge. */
record HatchetfishDepth(int light,double target) {
    static final HatchetfishDepth DARK=new HatchetfishDepth(0,Double.NaN);

    /** The light reading traced open water from the fish to the first sky-lit cell.
     * Require the same fifteen water cells as a spawning column, even at the top of the climb. */
    static double target(LevelReader sea,BlockPos fish,BlockPos top,long clock) {
        if(!sea.hasChunkAt(fish)||!sea.getBlockState(top).isAir()||!clear(sea,top.below()))return Double.NaN;
        for(int y=fish.getY()-1;y>=top.getY()-15;y--)
            if(!clear(sea,fish.atY(y)))return Double.NaN;
        // Half a minute each way, through dusk and dawn. Never chase the air itself.
        double night=Math.clamp(Math.min(clock-12000,24000-clock)/600D,0,1);
        return top.getY()-11.5+7*night;
    }

    double steer(LevelReader sea,AABB body,Vec3 drift,double school,int alarm,int hurt) {
        if(!Double.isFinite(target)||alarm>0||hurt>0)return Double.NaN;
        double lift=Math.clamp((target-body.minY)*.065+.35*school,-.03,.03);
        // The pitched fork can reach .56 above the pivot and .49 horizontally.
        var sweep=body.inflate(.35,.13,.35).expandTowards(0,.12,0).expandTowards(drift).expandTowards(0,lift,0);
        var lo=BlockPos.containing(sweep.minX,sweep.minY,sweep.minZ);
        var hi=BlockPos.containing(sweep.maxX,sweep.maxY,sweep.maxZ);
        if(!sea.hasChunksAt(lo,hi))return Double.NaN;
        for(var p:BlockPos.betweenClosed(lo,hi))if(!clear(sea,p))return Double.NaN;
        return lift;
    }

    private static boolean clear(LevelReader sea,BlockPos p) {
        var state=sea.getBlockState(p);
        return state.is(Blocks.WATER)&&state.getFluidState().isSource();
    }
}
