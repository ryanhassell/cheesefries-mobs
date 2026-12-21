package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.wood.TreeHollowBlock;
import org.realisticworldgen.fabric.wood.TreeHollowBlock.Held;
import org.realisticworldgen.fabric.wood.Wood;

public class SableLarderGameTests {
    @GameTest
    public void investigateOnlyVisibleSeasonalFood(GameTestHelper helper) {
        var level=helper.getLevel();
        var sable=SmallFaunaContent.SABLE.create(level,EntitySpawnReason.SPAWN_ITEM_USE);
        var bed=new BlockPos(2,2,2);
        helper.setBlock(bed.below(),Blocks.PODZOL);
        sable.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(bed)),0,0);
        sable.setOnGround(true);
        helper.assertTrue(level.addFreshEntity(sable),"sable added");
        var tree=BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath("realistic_worldgen","tree_hollow"));
        var spot=bed.offset(3,1,0);
        helper.setBlock(spot,Blocks.SPRUCE_LOG);
        helper.assertTrue(SableLarder.find(sable,.875F)==null,"ordinary log");
        if(!(tree instanceof TreeHollowBlock)) {
            helper.succeed();
            return;
        }
        var cones=tree.defaultBlockState().setValue(TreeHollowBlock.WOOD,Wood.SPRUCE)
                .setValue(TreeHollowBlock.HELD,Held.CONES).setValue(TreeHollowBlock.FACING,Direction.WEST);
        helper.setBlock(spot,cones);
        helper.assertTrue(SableLarder.find(sable,.625F)==null,"wrong season for cones");
        var target=SableLarder.find(sable,.875F);
        helper.assertTrue(target!=null&&target.point(sable,1),"winter cone store");
        helper.assertTrue(level.getBlockState(target.pos())==target.state(),"contents untouched");
        helper.setBlock(spot,cones.setValue(TreeHollowBlock.HELD,Held.EMPTY));
        helper.assertTrue(!target.point(sable,2),"empty store stops the cue");
        helper.setBlock(spot,cones.setValue(TreeHollowBlock.HELD,Held.BERRIES));
        helper.assertTrue(SableLarder.find(sable,.625F)!=null,"autumn berry store");
        helper.assertTrue(SableLarder.find(sable,.875F)==null,"winter berries ignored");
        helper.setBlock(spot.west(),Blocks.STONE);
        helper.assertTrue(SableLarder.find(sable,.625F)==null,"blocked mouth");
        helper.succeed();
    }
}
