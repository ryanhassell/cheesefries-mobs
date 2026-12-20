package org.realisticworldgen.fabric;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class OtterFloorTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void anUrchinCanOnlyFeedOneDiverAfterSuccessfulRemoval() {
        var present=new AtomicBoolean(true);
        assertFalse(SeaOtter.harvestUrchin(false,true,()->fail("rule changed")));
        assertFalse(SeaOtter.harvestUrchin(true,true,()->false));
        assertTrue(SeaOtter.harvestUrchin(true,true,()->present.getAndSet(false)));
        assertFalse(SeaOtter.harvestUrchin(true,true,()->present.getAndSet(false)));
        assertFalse(SeaOtter.harvestUrchin(true,false,()->fail("urchin replaced")));
    }

    @Test void shellsCannotReplaceAquaticPlantsWaterloggedBuildsOrFlowingWater() {
        assertTrue(SeaOtter.shellSpace(Blocks.WATER.defaultBlockState()));
        assertTrue(SeaOtter.shellSpace(Blocks.AIR.defaultBlockState()));
        assertFalse(SeaOtter.shellSpace(Blocks.WATER.defaultBlockState().setValue(BlockStateProperties.LEVEL,3)));
        assertFalse(SeaOtter.shellSpace(Blocks.SEAGRASS.defaultBlockState()));
        assertFalse(SeaOtter.shellSpace(Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true)));
        assertFalse(SeaOtter.shellSpace(Blocks.KELP.defaultBlockState()));
    }
}
