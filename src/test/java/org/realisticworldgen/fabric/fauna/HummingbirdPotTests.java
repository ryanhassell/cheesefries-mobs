package org.realisticworldgen.fabric.fauna;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FlowerPotBlock;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HummingbirdPotTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void bloomChecksReceiveTheActualFlower() {
        for(var block:List.of(Blocks.POTTED_DANDELION,Blocks.POTTED_POPPY,Blocks.POTTED_BLUE_ORCHID,
                Blocks.POTTED_ALLIUM,Blocks.POTTED_AZURE_BLUET,Blocks.POTTED_RED_TULIP,Blocks.POTTED_ORANGE_TULIP,
                Blocks.POTTED_WHITE_TULIP,Blocks.POTTED_PINK_TULIP,Blocks.POTTED_OXEYE_DAISY,Blocks.POTTED_CORNFLOWER)) {
            var pot=(FlowerPotBlock)block;
            assertSame(pot.getPotted(),Hummingbird.gardenFlower(pot));
        }
    }

    @Test void emptyHazardousAndSpecialPotsStayOutOfTheRound() {
        for(var block:List.of(Blocks.FLOWER_POT,Blocks.POTTED_FERN,Blocks.POTTED_CACTUS,Blocks.POTTED_OAK_SAPLING,
                Blocks.POTTED_WITHER_ROSE,Blocks.POTTED_LILY_OF_THE_VALLEY,Blocks.POTTED_GOLDEN_DANDELION,
                Blocks.POTTED_CLOSED_EYEBLOSSOM,Blocks.POTTED_OPEN_EYEBLOSSOM))
            assertNull(Hummingbird.gardenFlower((FlowerPotBlock)block));
    }
}
