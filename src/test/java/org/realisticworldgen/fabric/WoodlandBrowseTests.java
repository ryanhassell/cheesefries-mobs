package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.wood.Wood;

import static org.junit.jupiter.api.Assertions.*;

class WoodlandBrowseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void bankFoodExcludesCropsAndConstructionWood() {
        assertTrue(Beaver.bankFood(Blocks.SEAGRASS.defaultBlockState()));
        assertTrue(Beaver.bankFood(Blocks.SUGAR_CANE.defaultBlockState()));
        assertTrue(Beaver.bankFood(Blocks.LILY_PAD.defaultBlockState()));
        assertFalse(Beaver.bankFood(Blocks.WHEAT.defaultBlockState()));
        assertFalse(Beaver.bankFood(Blocks.OAK_LOG.defaultBlockState()));
        assertFalse(Beaver.bankFood(Blocks.AIR.defaultBlockState()));
    }

    @Test void driftingAwayOrAroundACornerEndsBrowsing() {
        var plant=new BlockPos(-16,64,0);
        assertTrue(Beaver.withinBite(plant.east(),plant));
        assertFalse(Beaver.withinBite(plant.east(2),plant));
        assertFalse(Beaver.withinBite(plant.east().north(),plant));
        assertFalse(Beaver.withinBite(plant.below(),plant));
        assertFalse(Beaver.withinBite(plant,null));
    }

    @Test void twoCrumbPulsesPerMealOnlyWithTheCorrectFoodInPaws() {
        int nuts=0,cones=0;
        for(int i=0;i<=Squirrel.STRIP_TICKS;i++) {
            if(Squirrel.biteAt(Squirrel.Work.EAT,Wood.Nut.ACORN,i)) nuts++;
            if(Squirrel.biteAt(Squirrel.Work.STRIP,Wood.Nut.CONE,i)) cones++;
            assertFalse(Squirrel.biteAt(Squirrel.Work.STRIP,Wood.Nut.ACORN,i));
            assertFalse(Squirrel.biteAt(Squirrel.Work.EAT,null,i));
            assertFalse(Squirrel.biteAt(Squirrel.Work.DIG,Wood.Nut.ACORN,i));
        }
        assertEquals(2,nuts);
        assertEquals(2,cones);
    }
}
