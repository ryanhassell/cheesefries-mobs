package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

public class BoarFloatGameTests {
    @GameTest
    public void aRootedColumnSamplesOneLooseStoneWithoutMiningIt(GameTestHelper helper) {
        var level=helper.getLevel();
        var top=helper.absolutePos(new BlockPos(2,3,2));
        var bed=top.below(3);
        var roots=new ItemStack(Items.HANGING_ROOTS);
        var id=Identifier.fromNamespaceAndPath("realistic_worldgen","ore_float_iron");
        var host=Identifier.fromNamespaceAndPath("realistic_worldgen","granite_iron_ore");
        var ore=BuiltInRegistries.BLOCK.getOptional(host).orElse(Blocks.IRON_ORE);
        level.setBlockAndUpdate(top,Blocks.ROOTED_DIRT.defaultBlockState());
        level.setBlockAndUpdate(top.below(),Blocks.DIRT.defaultBlockState());
        level.setBlockAndUpdate(top.below(2),Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(bed,ore.defaultBlockState());
        helper.assertTrue(id.equals(BoarFloat.sample(level,top,roots)),"shallow iron");
        var find=BoarFloat.sift(level,top,roots);
        if(BuiltInRegistries.BLOCK.getOptional(id).isPresent()) {
            helper.assertTrue(find.getCount()==1&&(find.is(Items.FLINT)||find.is(Items.IRON_NUGGET)
                    ||find.is(Items.RAW_IRON)),"one-piece iron float table");
        } else helper.assertTrue(find==roots,"no float registration keeps the original stack");
        helper.assertTrue(level.getBlockState(top).is(Blocks.ROOTED_DIRT)&&level.getBlockState(bed).is(ore)
                &&level.getBlockState(top.above()).isAir(),"neither mine the ore nor place float");
        level.setBlockAndUpdate(bed,Blocks.STONE.defaultBlockState());
        helper.assertTrue(BoarFloat.sift(level,top,roots)==roots,"removing the ore removes the clue");
        helper.succeed();
    }
}
