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

    @Test void emergencyLandingsRecognizeWaterInsideAquaticPlants() {
        var water=Blocks.WATER.defaultBlockState();
        for(var block:new net.minecraft.world.level.block.Block[]{
                Blocks.WATER,Blocks.SEAGRASS,Blocks.TALL_SEAGRASS,Blocks.KELP,Blocks.KELP_PLANT}) {
            var state=block.defaultBlockState();
            assertTrue(HedgehogShoulder.landingWater(state));
            assertTrue(HedgehogShoulder.fallbackSpace(state,water));
            assertFalse(HedgehogShoulder.fallbackSpace(state,Blocks.MAGMA_BLOCK.defaultBlockState()));
        }
        var slab=Blocks.OAK_SLAB.defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED,true);
        for(var state:java.util.List.of(slab,Blocks.BUBBLE_COLUMN.defaultBlockState(),Blocks.NETHER_PORTAL.defaultBlockState())) {
            assertFalse(HedgehogShoulder.landingWater(state));
            assertFalse(HedgehogShoulder.fallbackSpace(state,water));
        }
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
