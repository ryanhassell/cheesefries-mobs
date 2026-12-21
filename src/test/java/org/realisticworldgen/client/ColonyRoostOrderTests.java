package org.realisticworldgen.client;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class ColonyRoostOrderTests {
    @Test void matchesEveryVanillaTieAtOrigin() { check(BlockPos.ZERO); }
    @Test void crossesNegativeChunkEdges() { check(new BlockPos(-16,-63,-1)); }
    @Test void crossesPositiveChunkEdges() { check(new BlockPos(15,319,32)); }
    @Test void reusesOffsetsWithoutRetainingThePreviousHome() {
        check(new BlockPos(512,3,-17));
        check(new BlockPos(-513,25,63));
    }

    private static void check(BlockPos home) {
        var cell=new BlockPos.MutableBlockPos();
        int index=0;
        for(var expected:BlockPos.withinManhattan(home,18)) {
            CaveColonyRenderer.restCell(cell,home,index++);
            assertEquals(expected,cell);
        }
        assertEquals(index,CaveColonyRenderer.restCells());
    }
}
