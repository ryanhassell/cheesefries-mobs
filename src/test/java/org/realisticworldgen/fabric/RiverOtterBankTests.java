package org.realisticworldgen.fabric;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RiverOtterBankTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void noGenerationReadEscapesAnyEdgeOrCorner() {
        for (int x : new int[]{-4976, -16, 0, 16}) for (int z : new int[]{-16, 0, 4240}) {
            var center = ChunkPos.containing(new BlockPos(x, 63, z));
            for (int dx = 0; dx < 16; ++dx) for (int dz = 0; dz < 16; ++dz) {
                var at = new BlockPos(x + dx, 63, z + dz);
                assertEquals(0, RiverOtter.bankValue(at, center, pos -> {
                    assertEquals(center, ChunkPos.containing(pos));
                    return false;
                }));
            }
        }
    }

    @Test void anUnfinishedNeighbourDoesNotDisqualifyTheBankOrAffectLivePathfinding() {
        var at = new BlockPos(-4961, 63, 4255);
        var center = ChunkPos.containing(at);
        for (var dir : Direction.Plane.HORIZONTAL) {
            var water = at.relative(dir);
            assertEquals(3, RiverOtter.bankValue(at, null, water::equals));
            float expected = center.equals(ChunkPos.containing(water)) ? 3 : 0;
            assertEquals(expected, RiverOtter.bankValue(at, center, water::equals));
        }
        assertEquals(10, RiverOtter.bankValue(at, center, at::equals));
        assertEquals(0, RiverOtter.bankValue(at.south(), center, pos -> fail("off-chunk read")));
    }
}
