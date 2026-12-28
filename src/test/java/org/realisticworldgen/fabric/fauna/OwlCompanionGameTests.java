package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.phys.Vec3;

/** Isolate flight selection from the random wild patrol and from physics between ticks. */
public class OwlCompanionGameTests {
    @GameTest
    public void bothOwlsWaitForFoodThenTakeWingAndHeedStay(GameTestHelper h) {
        var world=h.getLevel();
        var centre=new BlockPos(4,4,4);
        var from=centre.offset(-3,0,-3);
        var near=h.absolutePos(centre);
        var player=h.makeMockServerPlayerInLevel();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        h.setBlock(from.below(),Blocks.STONE);
        h.setBlock(centre.below(),Blocks.STONE);
        h.setBlock(centre.east(2).below(),Blocks.MAGMA_BLOCK);
        h.setBlock(centre.south(2).below(),Blocks.STONE);
        h.setBlock(centre.south(2),Blocks.WATER);
        for(var type:java.util.List.of(HuntingOwls.BARN,HuntingOwls.SNOWY)) {
            var owl=type.create(world,EntitySpawnReason.COMMAND);
            var goal=owl.new CompanionGoal();
            owl.snapTo(Vec3.atBottomCenterOf(h.absolutePos(from)),0,0);
            owl.setOnGround(true);
            h.assertTrue(world.addFreshEntity(owl),"owl added");
            player.snapTo(owl.position().add(1,0,0));
            player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            h.assertFalse(owl.calmAround(player)||goal.canUse(),"wild owl keeps its alarm");
            player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(owl.snowy()?Items.RABBIT:Items.CHICKEN));
            h.assertTrue(owl.calmAround(player)&&goal.canUse(),"food allows a quiet approach");
            WildCompanions.bond(owl,player);
            h.assertTrue(owl.calmAround(null)&&owl.shouldBeSaved(),"bonded owl stays in its save");
            player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            player.snapTo(Vec3.atBottomCenterOf(near));
            // Keep all landing candidates except one unsafe or unsupported.
            h.assertTrue(owl.landing(world,near)==null,"no landing on magma or in water");
            h.setBlock(centre.north(2).below(),Blocks.STONE);
            h.setBlock(centre.north(2),Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS,4));
            Vec3 spot=owl.landing(world,near);
            h.assertTrue(spot!=null&&BlockPos.containing(spot).equals(near.north(2))&&spot.y>near.getY(),
                    "find a perch on top of a snow layer");
            owl.snapTo(owl.position().add(0,3,0));
            goal.start();
            goal.tick();
            h.assertTrue(owl.flight().flying()&&near.north(2).equals(owl.flight().target()),"fly near the owner");
            WildCompanions.offer(player,InteractionHand.MAIN_HAND,owl);
            goal.tick();
            h.assertTrue(WildCompanions.staying(owl)&&!owl.flight().flying(),"stay cancels the flight");
            goal.stop();
            owl.discard();
            h.setBlock(centre.north(2),Blocks.AIR);
            h.setBlock(centre.north(2).below(),Blocks.AIR);
        }
        h.succeed();
    }
}
