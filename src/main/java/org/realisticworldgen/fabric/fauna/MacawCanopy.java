package org.realisticworldgen.fabric.fauna;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.LeavesBlock;

/** A seat is the air cell above a dry leaf crown. Never probe an unloaded column. */
final class MacawCanopy {
    private MacawCanopy() {}

    static boolean holds(LevelReader level,BlockPos air) {
        if(!level.hasChunkAt(air))return false;
        var support=level.getBlockState(air.below());
        return (support.getBlock() instanceof LeavesBlock||support.is(BlockTags.LEAVES))
                &&support.getFluidState().isEmpty()&&level.getBlockState(air).isAir()
                &&level.getBlockState(air.above()).isAir();
    }

    /** Nearest columns first, one bird per column. The same crown yields the same order on each client. */
    static List<MacawSites.Landing> seats(LevelReader level,BlockPos centre,int limit) {
        var out=new ArrayList<MacawSites.Landing>();
        for(int radius=0;radius<=3;radius++)for(int x=-radius;x<=radius;x++)for(int z=-radius;z<=radius;z++) {
            if(Math.max(Math.abs(x),Math.abs(z))!=radius)continue;
            var column=centre.offset(x,0,z);
            if(!level.hasChunkAt(column))continue;
            for(int dy=2;dy>=-2;dy--) {
                var air=column.above(dy);
                if(!holds(level,air))continue;
                out.add(new MacawSites.Landing(air,Direction.UP));
                if(out.size()>=limit)return List.copyOf(out);
                break;
            }
        }
        return List.copyOf(out);
    }
}
