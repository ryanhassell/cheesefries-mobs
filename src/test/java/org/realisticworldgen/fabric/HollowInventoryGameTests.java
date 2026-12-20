package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.gamerules.GameRules;
import org.realisticworldgen.fabric.wood.Hollows;
import org.realisticworldgen.fabric.wood.TreeHollowBlock;
import org.realisticworldgen.fabric.wood.TreeHollowBlock.Held;

public class HollowInventoryGameTests {
    @GameTest
    public void woodpeckerExcavationRespectsBuiltSupportsAndGriefing(GameTestHelper h) {
        var level=h.getLevel();
        var rules=level.getGameRules();
        boolean prior=rules.get(GameRules.MOB_GRIEFING);
        var log=h.absolutePos(new BlockPos(3,3,3));
        var support=log.below(2);
        var roof=log.above(2);
        var cells=java.util.List.of(support,log.below(),log,log.above(),roof);
        var states=cells.stream().map(level::getBlockState).toList();
        try {
            for(var p:cells) level.setBlock(p,Blocks.OAK_LOG.defaultBlockState(),18);
            level.setBlock(roof,Blocks.AIR.defaultBlockState(),18);
            level.setBlock(support,Blocks.DIRT.defaultBlockState(),18);
            rules.set(GameRules.MOB_GRIEFING,true,level.getServer());
            h.assertTrue(Hollows.bored(level,log)!=null,"exposed tree on soil");
            level.setBlock(support,Blocks.OAK_PLANKS.defaultBlockState(),18);
            h.assertTrue(Hollows.bored(level,log)==null,"post on planks");
            level.setBlock(support,Blocks.DIRT.defaultBlockState(),18);
            level.setBlock(roof,Blocks.OAK_SLAB.defaultBlockState(),18);
            h.assertTrue(Hollows.bored(level,log)==null,"post below a roof");
            level.setBlock(roof,Blocks.AIR.defaultBlockState(),18);
            rules.set(GameRules.MOB_GRIEFING,false,level.getServer());
            h.assertTrue(Hollows.boreable(level,log),"suitable existing trunk");
            h.assertTrue(Hollows.bored(level,log)==null,"excavation disabled");
        } finally {
            rules.set(GameRules.MOB_GRIEFING,prior,level.getServer());
            for(int i=0;i<cells.size();i++) level.setBlock(cells.get(i),states.get(i),18);
        }
        h.succeed();
    }

    @GameTest
    public void eachPlayerDepositReturnsOneByHandOrLootTable(GameTestHelper h) {
        var level=h.getLevel();
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        var at=h.absolutePos(new BlockPos(3,3,3));
        var hit=new BlockHitResult(Vec3.atCenterOf(at),Direction.SOUTH,at,false);
        var empty=TreeHollowBlock.of(Blocks.OAK_LOG.defaultBlockState(),Direction.SOUTH,Held.EMPTY);
        var hand=InteractionHand.MAIN_HAND;
        int checked=0;
        for(var held:Held.values()) {
            if(!(held.store()||held.litter())||held.itemId()==null)continue;
            var stack=new ItemStack(held.item(),2);
            player.setItemInHand(hand,stack);
            level.setBlockAndUpdate(at,empty);
            empty.useItemOn(stack,level,player,hand,hit);
            var filled=level.getBlockState(at);
            h.assertTrue(filled.getValue(TreeHollowBlock.HELD)==held&&stack.getCount()==1,"deposit "+held);
            empty.useItemOn(stack,level,player,hand,hit);
            h.assertTrue(stack.getCount()==1,"no second charge "+held);
            var loot=Block.getDrops(filled,level,at,null,player,new ItemStack(Items.IRON_AXE));
            int amount=loot.stream().filter(item->item.is(held.item())).mapToInt(ItemStack::getCount).sum();
            h.assertTrue(amount==1,"mining pays one "+held+", got "+amount);
            player.setItemInHand(hand,ItemStack.EMPTY);
            filled.useWithoutItem(level,player,hit);
            h.assertTrue(level.getBlockState(at)==empty,"empty state restored after "+held);
            level.setBlockAndUpdate(at,Blocks.STONE.defaultBlockState());
            filled.useWithoutItem(level,player,hit);
            h.assertTrue(level.getBlockState(at).is(Blocks.STONE),"stale click preserves replacement");
            var found=level.getEntitiesOfClass(ItemEntity.class,new AABB(at).inflate(2),e->e.getItem().is(held.item()));
            h.assertTrue(found.size()==1&&found.getFirst().getItem().getCount()==1,"one payout "+held);
            found.getFirst().discard();
            checked++;
        }
        h.assertTrue(checked==11,"all eleven deposit types, got "+checked);
        h.succeed();
    }

    @GameTest
    public void aStoreCanOnlyFeedOneSquirrel(GameTestHelper h) {
        var level=h.getLevel();
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        var at=h.absolutePos(new BlockPos(3,3,3));
        var hit=new BlockHitResult(Vec3.atCenterOf(at),Direction.SOUTH,at,false);
        var empty=TreeHollowBlock.of(Blocks.OAK_LOG.defaultBlockState(),Direction.SOUTH,Held.EMPTY);
        var food=new ItemStack(Items.SWEET_BERRIES);
        player.setItemInHand(InteractionHand.MAIN_HAND,food);
        level.setBlockAndUpdate(at,empty);
        empty.useItemOn(food,level,player,InteractionHand.MAIN_HAND,hit);
        var full=level.getBlockState(at);
        h.assertTrue(food.isEmpty()&&TreeHollowBlock.empty(level,at,full),"first raid succeeds");
        h.assertTrue(level.getBlockState(at)==empty,"clear the single-item marker");
        h.assertFalse(TreeHollowBlock.empty(level,at,full),"same store cannot be raided twice");
        level.setBlockAndUpdate(at,Blocks.STONE.defaultBlockState());
        h.assertFalse(TreeHollowBlock.empty(level,at,full),"abandon replaced den");
        h.assertTrue(level.getBlockState(at).is(Blocks.STONE),"keep replacement");
        h.succeed();
    }
}
