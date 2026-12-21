package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.RiverOtter;

/** BF-B4. Settle tail-down on an ordinary breath only where the whole pivot fits.
 * BreathGoal keeps the air budget, navigation and vertical surface hold. */
final class SealBottle {
    private SealBottle() {}

    static boolean ready(LevelReader sea,Vec3 feet,Vec3 motion,boolean pup,float scale,float eyes,boolean quiet) {
        if(!quiet||scale<.89F||scale>1.11F||motion.horizontalDistanceSqr()>.08*.08
                ||Math.abs(motion.y)>.04) return false;
        int y=Mth.floor(feet.y);
        double r=pup?.75:1.35;
        var low=BlockPos.containing(feet.x-r,y-(pup?1:2),feet.z-r);
        var high=BlockPos.containing(feet.x+r,y+1,feet.z+r);
        if(!sea.hasChunksAt(low,high)) return false;
        // With air above, a full source has its own fluid height.
        double surface=y+Blocks.WATER.defaultBlockState().getFluidState().getOwnHeight();
        if(Math.abs(feet.y-RiverOtter.holdTarget(surface,eyes))>.025) return false;
        for(var pos:BlockPos.betweenClosed(low,high)) {
            var state=sea.getBlockState(pos);
            if(pos.getY()>y) {
                if(!state.isAir()) return false;
            } else if(!state.is(Blocks.WATER)||!state.getFluidState().isSource()) return false;
        }
        return true;
    }

    static Vec3 settle(Vec3 drift) {
        return drift.multiply(.78,1,.78);
    }
}
