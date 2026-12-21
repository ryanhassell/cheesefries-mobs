package org.realisticworldgen.fabric.mob;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ShoreEntryTests {
    private static final BlockPos BANK=new BlockPos(16,63,-1);

    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void shallowEntryClosesWhenTheSurfaceFreezes() {
        var water=Blocks.WATER.defaultBlockState();
        var level=EmptyBlockGetter.INSTANCE;
        assertTrue(ShoreEntry.clear(level,BANK,water,Blocks.AIR.defaultBlockState()));
        assertFalse(ShoreEntry.clear(level,BANK,water,Blocks.ICE.defaultBlockState()));
    }

    @Test void submergedCellIsNotAnEntranceUnderTheIce() {
        var water=Blocks.WATER.defaultBlockState();
        assertFalse(ShoreEntry.clear(EmptyBlockGetter.INSTANCE,BANK,water,water));
    }

    @Test void waterloggedFenceIsNotAnEscape() {
        var fence=Blocks.OAK_FENCE.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true);
        assertFalse(fence.getFluidState().isEmpty());
        assertFalse(ShoreEntry.clear(EmptyBlockGetter.INSTANCE,BANK,fence,Blocks.AIR.defaultBlockState()));
    }

    @Test void passableWaterPlantDoesNotBlockEntry() {
        assertTrue(ShoreEntry.clear(EmptyBlockGetter.INSTANCE,BANK,
                Blocks.SEAGRASS.defaultBlockState(),Blocks.AIR.defaultBlockState()));
    }
}
