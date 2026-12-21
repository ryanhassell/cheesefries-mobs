package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** A cosmetic rasp on a submerged reef. Never consumes a block, feeds the crawler or drops an item. */
final class SeaSlugGraze {
    static final int BETWEEN_STARTS=8*Crawler.CHECK_EVERY;
    // The 6-texel slug turns with the crawl heading. Cover the whole head sweep even on a diagonal.
    static final double REACH=.25;
    private int ready=Crawler.CHECK_EVERY;
    private int end;
    private Vec3 anchor;

    boolean active() {return anchor!=null;}
    void cancel() {anchor=null;}

    /** Starts only on an ordinary crawler look. The pause fits before the next look, even on a turn. */
    void update(LevelReader sea,int age,boolean look,boolean calm,Vec3 feet) {
        if(active()) {
            if(!calm||age>=end||!anchor.equals(feet)||!suitable(sea,feet)) cancel();
        } else if(look&&calm&&age>=ready&&suitable(sea,feet)) {
            anchor=feet;
            end=age+SeaSlug.GRAZE_TICKS;
            ready=age+BETWEEN_STARTS;
        }
    }

    private static boolean substrate(BlockState bed) {
        return bed.is(Blocks.WET_SPONGE)||bed.is(Blocks.TUBE_CORAL_BLOCK)||bed.is(Blocks.BRAIN_CORAL_BLOCK)
                ||bed.is(Blocks.BUBBLE_CORAL_BLOCK)||bed.is(Blocks.FIRE_CORAL_BLOCK)||bed.is(Blocks.HORN_CORAL_BLOCK);
    }

    static boolean suitable(LevelReader sea,Vec3 feet) {
        int y=Mth.floor(feet.y);
        if(feet.y!=y) return false;
        var cell=new BlockPos.MutableBlockPos();
        int x1=Mth.floor(feet.x+REACH),z1=Mth.floor(feet.z+REACH);
        for(int x=Mth.floor(feet.x-REACH);x<=x1;x++) for(int z=Mth.floor(feet.z-REACH);z<=z1;z++) {
            cell.set(x,y,z);
            if(!sea.hasChunkAt(cell)) return false;
            var water=sea.getBlockState(cell);
            if(!water.is(Blocks.WATER)||!water.getFluidState().isSource()
                    ||!substrate(sea.getBlockState(cell.set(x,y-1,z)))) return false;
        }
        return true;
    }
}
