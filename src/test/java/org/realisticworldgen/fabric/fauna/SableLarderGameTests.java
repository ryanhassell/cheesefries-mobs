package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.wood.TreeHollowBlock;
import org.realisticworldgen.fabric.wood.TreeHollowBlock.Held;
import org.realisticworldgen.fabric.wood.Wood;

public class SableLarderGameTests {
    @GameTest
    public void friendShowsBerriesWithoutFeedingOrPicking(GameTestHelper helper) {
        var level=helper.getLevel();
        var bed=new BlockPos(2,2,2);
        var bush=bed.south(3);
        for(var pos:new BlockPos[]{bed,bush,bed.east(2)}) helper.setBlock(pos.below(),Blocks.PODZOL);
        var sable=SmallFaunaContent.SABLE.create(level,EntitySpawnReason.COMMAND);
        sable.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(bed)),0,0);
        sable.setNoAi(true);
        helper.assertTrue(level.addFreshEntity(sable),"sable added");
        for(int i=0;i<2;i++) {sable.tickCount++;sable.aiStep();}
        sable.setNoAi(false);
        sable.setOnGround(true);
        var player=helper.makeMockServerPlayerInLevel();
        player.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(bed.east(2))));
        player.setOnGround(true);
        player.setDeltaMovement(Vec3.ZERO);
        player.setShiftKeyDown(true);
        var sample=new ItemStack(Items.SWEET_BERRIES,3);
        player.setItemInHand(InteractionHand.OFF_HAND,sample);
        var ripe=Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE,3);
        helper.setBlock(bush,ripe);
        var goal=new SableGoals.FollowTrusted(sable);
        helper.assertFalse(goal.canUse(),"stranger");
        long now=level.getGameTime();
        for(int i=Sable.TRUST_FULL;i>0;i--) sable.trusted(player.getUUID(),now-i*Sable.FEED_GAP);
        long until=sable.followUntil;
        helper.setBlock(bed.south(),Blocks.STONE);
        helper.assertFalse(new SableGoals.FollowTrusted(sable).canUse(),"cannot point through a wall");
        helper.setBlock(bed.south(),Blocks.AIR);
        helper.assertTrue(goal.canUse(),"ripe bush visible to a trusted companion");
        goal.start();
        goal.tick();
        helper.assertTrue(sable.standingNow()&&sable.doing()==MobBehaviour.Doing.SNIFF,"friend sniffs upright");
        helper.assertTrue(level.getBlockState(helper.absolutePos(bush))==ripe,"fruit left to the player");
        helper.setBlock(bush,ripe.setValue(SweetBerryBushBlock.AGE,1));
        goal.tick();
        helper.assertFalse(sable.standingNow()||goal.canContinueToUse(),"stop when the bush is picked");
        helper.assertFalse(new SableGoals.FollowTrusted(sable).canUse(),"unripe bush");
        helper.assertTrue(sample.getCount()==3&&sable.followUntil==until,"no feeding or trust extension");
        helper.succeed();
    }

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
