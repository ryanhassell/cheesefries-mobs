package org.realisticworldgen.fabric.fauna;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FrostlingIceEdgeTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void frozenPackNeverSamplesAnUnfinishedNeighbour() {
        for(var center:new ChunkPos[]{new ChunkPos(-2,-416),new ChunkPos(3,-392)}) {
            for(int x=0;x<16;x++) for(int z=0;z<16;z++) {
                var base=new BlockPos(center.getMinBlockX()+x,63,center.getMinBlockZ()+z);
                assertEquals(4,Frostling.iceValue(base,center,p->{
                    assertTrue(center.contains(p),()->"generation read "+p+" outside "+center);
                    return false;
                }));
            }
        }
    }

    @Test void localWaterStillScoresAndLivePathsCanSeeAcrossTheSeam() {
        var base=new BlockPos(-32,63,-6648);
        var center=ChunkPos.containing(base);
        for(var side:Direction.Plane.HORIZONTAL) {
            var water=base.relative(side);
            assertEquals(center.contains(water)?9:4,Frostling.iceValue(base,center,water::equals));
            assertEquals(9,Frostling.iceValue(base,null,water::equals));
        }
        assertEquals(4,Frostling.iceValue(base,null,p->false));
    }
}
