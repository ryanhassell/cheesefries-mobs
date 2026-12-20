package org.realisticworldgen.fabric;

import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HedgehogLandingTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void noDryFloorDoesNotMakeLavaOrPowderSnowSafe() {
        var air=Blocks.AIR.defaultBlockState();
        var water=Blocks.WATER.defaultBlockState();
        for(var block:new net.minecraft.world.level.block.Block[]{Blocks.LAVA,Blocks.MAGMA_BLOCK,Blocks.POWDER_SNOW}) {
            assertFalse(HedgehogShoulder.fallbackSpace(block.defaultBlockState(),air));
            assertFalse(HedgehogShoulder.fallbackSpace(air,block.defaultBlockState()));
        }
        assertTrue(HedgehogShoulder.fallbackSpace(water,water));
        assertTrue(HedgehogShoulder.fallbackSpace(air,water));
        assertTrue(HedgehogShoulder.fallbackSpace(air,air));
    }
}
