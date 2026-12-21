package org.realisticworldgen.fabric.fauna;

import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.material.FluidState;

/** Synchronous vertical probes. Chunk availability is constant along Y, never cached between calls. */
record PelagicWater(Predicate<FluidState> water) {
    static final PelagicWater SEA=new PelagicWater(fluid->fluid.is(FluidTags.WATER));

    private boolean openLoaded(LevelReader level,BlockPos p) {
        var state=level.getBlockState(p);
        return water.test(state.getFluidState())&&state.getCollisionShape(level,p).isEmpty();
    }

    /** Count open cells, starting at the fish. An unavailable column is distinct from zero depth. */
    int depth(LevelReader level,BlockPos fish,int limit) {
        if(!level.hasChunkAt(fish))return -1;
        var cell=fish.mutable();
        for(int i=0;i<limit;i++) {
            if(!openLoaded(level,cell))return i;
            cell.move(Direction.UP);
        }
        return limit;
    }

    boolean surfaceEdge(LevelReader level,BlockPos rim) {
        return level.hasChunkAt(rim)&&openLoaded(level,rim.below())&&openLoaded(level,rim.below(2))
                &&level.getBlockState(rim).isAir();
    }
}
