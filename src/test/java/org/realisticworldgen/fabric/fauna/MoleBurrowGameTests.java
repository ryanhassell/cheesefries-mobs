package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;

/** Drive the animal's actual cycle on an ordinary grass block. */
public class MoleBurrowGameTests {
    @GameTest
    public void moleDigsOnceAtItsFeet(GameTestHelper helper) {
        var level=helper.getLevel();
        var rules=level.getGameRules();
        var prior=rules.get(GameRules.MOB_GRIEFING);
        var cell=helper.absolutePos(new BlockPos(2,2,2));
        var floor=cell.below();
        var next=floor.east();
        var old=Identifier.fromNamespaceAndPath("realistic_worldgen","molehill");
        helper.assertTrue(BuiltInRegistries.BLOCK.getOptional(old).isEmpty(),"obsolete block");
        helper.assertTrue(BuiltInRegistries.ITEM.getOptional(old).isEmpty(),"obsolete item");
        level.setBlockAndUpdate(cell,Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(next,Blocks.GRASS_BLOCK.defaultBlockState());
        var row=SmallFaunaStock.byId("mole");
        try {
            for(boolean allow:new boolean[]{false,true}) {
                rules.set(GameRules.MOB_GRIEFING,allow,level.getServer());
                level.setBlockAndUpdate(floor,Blocks.GRASS_BLOCK.defaultBlockState());
                helper.assertTrue(row.accepts.accepts(level,cell),"custom stock needs only soft soil");
                var mole=MoleContent.MOLE.create(level,EntitySpawnReason.NATURAL);
                mole.snapTo(cell.getX()+.5,cell.getY(),cell.getZ()+.5,0,0);
                mole.frighten();
                mole.cycleTick();
                helper.assertTrue(mole.cycle().phase()==MoleMoves.Phase.DIG,"starts burrowing");
                helper.assertTrue(level.getBlockState(floor).is(allow?Blocks.DIRT:Blocks.GRASS_BLOCK),"respects mob griefing");
                level.setBlockAndUpdate(floor,Blocks.GRASS_BLOCK.defaultBlockState());
                for(int t=0;t<MoleMoves.DIG;t++)mole.cycleTick();
                helper.assertTrue(mole.isRemoved(),"finishes the digging animation");
                helper.assertTrue(level.getBlockState(floor).is(Blocks.GRASS_BLOCK),"no repeated digging");
                helper.assertTrue(level.getBlockState(next).is(Blocks.GRASS_BLOCK),"neighbor undisturbed");
                helper.assertTrue(level.getBlockState(cell).isAir(),"no debris on the surface");
            }
            level.setBlockAndUpdate(floor,Blocks.FARMLAND.defaultBlockState());
            helper.assertTrue(!row.accepts.accepts(level,cell),"avoid farmland");
            level.setBlockAndUpdate(floor,Blocks.DIRT.defaultBlockState());
            helper.assertTrue(row.accepts.accepts(level,cell),"ordinary dirt is enough");
            level.setBlockAndUpdate(cell,Blocks.STONE.defaultBlockState());
            helper.assertTrue(!row.accepts.accepts(level,cell),"occupied cell");
        } finally {
            rules.set(GameRules.MOB_GRIEFING,prior,level.getServer());
        }
        helper.succeed();
    }
}
