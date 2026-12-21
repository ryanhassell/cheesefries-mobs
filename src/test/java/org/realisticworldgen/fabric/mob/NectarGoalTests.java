package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FlowerBedBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NectarGoalTests {
    @BeforeAll static void init() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void oneTallFlowerCannotPollinateItself() {
        var root=BlockPos.ZERO;
        var lower=Blocks.ROSE_BUSH.defaultBlockState();
        var upper=lower.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF,DoubleBlockHalf.UPPER);
        assertTrue(NectarGoal.samePlant(root,root.above(),upper));
        assertTrue(NectarGoal.samePlant(root.above(),root,lower));
        assertTrue(NectarGoal.samePlant(root,root,lower));
        assertFalse(NectarGoal.samePlant(root,root.east().above(),upper));
        assertFalse(NectarGoal.samePlant(root,root.above(),Blocks.CHERRY_LEAVES.defaultBlockState()));
    }

    @Test void pollinationCanGrowPetalsButCannotFarmDrops() {
        var petals=Blocks.PINK_PETALS.defaultBlockState();
        assertTrue(NectarGoal.dropsFlower(Blocks.ROSE_BUSH.defaultBlockState()));
        assertTrue(NectarGoal.dropsFlower(petals.setValue(FlowerBedBlock.AMOUNT,4)));
        assertFalse(NectarGoal.dropsFlower(petals.setValue(FlowerBedBlock.AMOUNT,3)));
        assertFalse(NectarGoal.dropsFlower(Blocks.SWEET_BERRY_BUSH.defaultBlockState()));
    }
}
