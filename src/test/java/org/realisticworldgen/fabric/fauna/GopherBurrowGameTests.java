package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;

public class GopherBurrowGameTests {
    @GameTest
    public void onlyTheVisitingGopherMovesSoil(GameTestHelper helper) {
        var level=helper.getLevel();
        var rules=level.getGameRules();
        var prior=rules.get(GameRules.MOB_GRIEFING);
        var cell=helper.absolutePos(new BlockPos(2,2,2));
        var floor=cell.below();
        for(String name:new String[]{"gopher_mound","molehill","spent_salmon","den_bedding",
                "fish_bones","scattered_bones","rock_scratches","fur_tufts","berry_stain"}) {
            var key=Identifier.fromNamespaceAndPath("realistic_worldgen",name);
            helper.assertTrue(BuiltInRegistries.BLOCK.getOptional(key).isEmpty(),"obsolete block "+name);
            helper.assertTrue(BuiltInRegistries.ITEM.getOptional(key).isEmpty(),"obsolete item "+name);
        }
        try {
            for(boolean allowed:new boolean[]{false,true}) {
                rules.set(GameRules.MOB_GRIEFING,allowed,level.getServer());
                level.setBlockAndUpdate(cell,Blocks.AIR.defaultBlockState());
                level.setBlockAndUpdate(floor,Blocks.GRASS_BLOCK.defaultBlockState());
                level.setBlockAndUpdate(floor.east(),Blocks.GRASS_BLOCK.defaultBlockState());
                var gopher=GopherContent.POCKET_GOPHER.create(level,EntitySpawnReason.NATURAL);
                gopher.snapTo(cell.getX()+.5,cell.getY(),cell.getZ()+.5,0,0);
                gopher.visitTick(false);
                helper.assertTrue(level.getBlockState(floor).is(allowed?Blocks.DIRT:Blocks.GRASS_BLOCK),"obey mobGriefing");
                helper.assertTrue(level.getBlockState(cell).isAir(),"no mound");
                helper.assertTrue(level.getBlockState(floor.east()).is(Blocks.GRASS_BLOCK),"no adjacent damage");
                level.setBlockAndUpdate(floor,Blocks.GRASS_BLOCK.defaultBlockState());
                while(gopher.visitTick(false)) {}
                helper.assertTrue(level.getBlockState(floor).is(Blocks.GRASS_BLOCK),"dig only once");
            }
            for(var block:new net.minecraft.world.level.block.Block[]{Blocks.FARMLAND,Blocks.DIRT_PATH,Blocks.GRAVEL,Blocks.MOSS_BLOCK}) {
                level.setBlockAndUpdate(floor,block.defaultBlockState());
                helper.assertTrue(!BurrowSoil.dig(level,cell)&&level.getBlockState(floor).is(block),"protected floor");
            }
        } finally {rules.set(GameRules.MOB_GRIEFING,prior,level.getServer());}
        helper.succeed();
    }
}
