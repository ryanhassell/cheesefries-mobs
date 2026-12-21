package org.realisticworldgen.fabric.fauna;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CraneGrassTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void aTurfOrStandingBladesMustActuallyBeWithinReach() {
        var air=Blocks.AIR.defaultBlockState();
        var turf=Blocks.GRASS_BLOCK.defaultBlockState();
        var dirt=Blocks.DIRT.defaultBlockState();
        var grass=Blocks.SHORT_GRASS.defaultBlockState();
        assertTrue(Crane.tuft(turf,air,air));
        assertTrue(Crane.tuft(dirt,grass,air));
        assertFalse(Crane.tuft(dirt,air,air));
        assertFalse(Crane.tuft(air,grass,air));
        assertFalse(Crane.tuft(turf,grass,Blocks.GLASS.defaultBlockState()));
        for(var b:new net.minecraft.world.level.block.Block[]{Blocks.SNOW,Blocks.WHEAT,Blocks.WATER,Blocks.FERN})
            assertFalse(Crane.tuft(turf,b.defaultBlockState(),air));
    }

    @Test void tallGrassNeedsBothHalvesInOrder() {
        var soil=Blocks.GRASS_BLOCK.defaultBlockState();
        var bottom=Blocks.TALL_GRASS.defaultBlockState();
        var top=bottom.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF,DoubleBlockHalf.UPPER);
        assertTrue(Crane.tuft(soil,bottom,top));
        assertFalse(Crane.tuft(soil,top,bottom));
        assertFalse(Crane.tuft(soil,bottom,bottom));
        assertFalse(Crane.tuft(soil,bottom,Blocks.AIR.defaultBlockState()));
    }
}
