package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class CaveColonyLightTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void candleFlamesDisturbTheRoostUntilSnuffed() {
        checkCandles(Blocks.CANDLE);
        Blocks.DYED_CANDLE.forEach(CaveColonyLightTests::checkCandles);
    }

    private static void checkCandles(Block block) {
        for(int count=1;count<=4;count++) {
            var state=block.defaultBlockState().setValue(BlockStateProperties.CANDLES,count);
            assertFalse(CaveColony.lamp(state));
            var lit=state.setValue(BlockStateProperties.LIT,true);
            assertTrue(CaveColony.lamp(lit),lit::toString);
            assertFalse(CaveColony.lamp(lit.setValue(BlockStateProperties.LIT,false)));
        }
    }

    @Test void candleCakesAlsoNeedAFlame() {
        checkCake(Blocks.CANDLE_CAKE);
        Blocks.DYED_CANDLE_CAKE.forEach(CaveColonyLightTests::checkCake);
        assertFalse(CaveColony.lamp(Blocks.CAKE.defaultBlockState()));
    }

    private static void checkCake(Block block) {
        var cake=block.defaultBlockState();
        assertFalse(CaveColony.lamp(cake));
        assertTrue(CaveColony.lamp(cake.setValue(BlockStateProperties.LIT,true)));
    }

    @Test void redstoneLampOnlyDisturbsARoostWhileItShines() {
        var off=Blocks.REDSTONE_LAMP.defaultBlockState();
        var on=off.setValue(BlockStateProperties.LIT,true);
        assertFalse(CaveColony.lamp(off));
        assertTrue(on.getLightEmission()>0);
        assertTrue(CaveColony.lamp(on));
        assertFalse(CaveColony.lamp(on.setValue(BlockStateProperties.LIT,false)));
        // Other glowing blocks with a lit property are not lamps.
        var furnace=Blocks.FURNACE.defaultBlockState().setValue(BlockStateProperties.LIT,true);
        assertTrue(furnace.getLightEmission()>0);
        assertFalse(CaveColony.lamp(furnace));
    }

    @Test void naturalCaveLightStillAllowsRest() {
        var berries=Blocks.CAVE_VINES.defaultBlockState().setValue(BlockStateProperties.BERRIES,true);
        assertTrue(berries.getLightEmission()>0);
        assertFalse(CaveColony.lamp(berries));
        assertFalse(CaveColony.lamp(Blocks.GLOW_LICHEN.defaultBlockState()));
        assertTrue(CaveColony.lamp(Blocks.TORCH.defaultBlockState()));
        assertTrue(CaveColony.lamp(Blocks.LANTERN.defaultBlockState()));
        var fire=Blocks.CAMPFIRE.defaultBlockState();
        assertTrue(CaveColony.lamp(fire));
        assertFalse(CaveColony.lamp(fire.setValue(BlockStateProperties.LIT,false)));
    }
}
