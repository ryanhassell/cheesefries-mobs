package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;

public class BurrowSpoilGameTests {
    @GameTest
    public void aDigSamplesTheRealLocalRockAndLeavesItIntact(GameTestHelper helper) {
        var level=helper.getLevel();
        var floor=new BlockPos(2,3,2);
        var ground=helper.absolutePos(floor);
        helper.setBlock(floor.above(),Blocks.AIR);
        helper.setBlock(floor,Blocks.DIRT);
        helper.setBlock(floor.below(),Blocks.DIRT);
        for(var rock:new net.minecraft.world.level.block.Block[]{Blocks.GRANITE,Blocks.DIORITE}) {
            helper.setBlock(floor.below(2),rock);
            var spoil=BurrowSpoil.sample(level,ground,Direction.UP);
            helper.assertTrue(spoil!=null&&spoil.chips().getState().is(rock),"loaded base stone tag follows actual rock");
            helper.assertTrue(!BurrowSoil.dig(level,ground.above()),"no terrain edit on bare dirt");
            helper.assertTrue(level.getBlockState(ground.below(2)).is(rock),"host intact");
        }
        helper.setBlock(floor.below(),Blocks.OAK_PLANKS);
        helper.assertTrue(BurrowSpoil.sample(level,ground,Direction.UP)==null,"floor blocks the hint");
        helper.succeed();
    }
}
