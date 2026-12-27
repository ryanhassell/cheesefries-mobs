package org.realisticworldgen.fabric.bird;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.fauna.RobinContent;
import org.realisticworldgen.fabric.wood.TreeHollowBlock;
import org.realisticworldgen.fabric.wood.WoodlandContent;

public final class RobinEaveGameTests {
    @GameTest(maxTicks=40)
    public void loneRobinInspectsAnEaveUntilItsApproachIsGlazed(GameTestHelper h) {
        var level=h.getLevel();
        var home=h.absolutePos(new BlockPos(3,3,2));
        var sill=home.south();
        var leaves=Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT,true);
        level.setBlockAndUpdate(home.north(),Blocks.OAK_PLANKS.defaultBlockState());
        level.setBlockAndUpdate(sill.below(),Blocks.OAK_LOG.defaultBlockState());
        var player=h.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        player.snapTo(Vec3.atBottomCenterOf(home.south(3).below()));
        player.setYRot(Direction.NORTH.toYRot());
        var item=new ItemStack(WoodlandContent.TREE_HOLLOW);
        player.setItemInHand(InteractionHand.MAIN_HAND,item);
        var hit=new BlockHitResult(Vec3.atCenterOf(home.north()).add(0,0,.5),Direction.SOUTH,home.north(),false);
        item.useOn(new UseOnContext(player,InteractionHand.MAIN_HAND,hit));
        var hollow=level.getBlockState(home);
        h.assertTrue(item.isEmpty()&&hollow.is(WoodlandContent.TREE_HOLLOW)
                &&hollow.getValue(TreeHollowBlock.FACING)==Direction.SOUTH,"hollow faces out over the sill");
        player.setGameMode(GameType.SPECTATOR); // A nearby standing player would flush the robin.
        level.setBlockAndUpdate(home.above(),leaves);
        level.setBlockAndUpdate(sill.above(),leaves);

        var robin=RobinContent.ROBIN.create(level,EntitySpawnReason.NATURAL);
        robin.snapTo(Vec3.atBottomCenterOf(sill));
        robin.setOnGround(true);
        robin.finalizeSpawn(level,level.getCurrentDifficultyAt(sill),EntitySpawnReason.NATURAL,null);
        h.assertTrue(level.addFreshEntity(robin)&&!robin.isNoAi(),"local adult present");
        var goal=robin.nestingPhase();
        h.startSequence().thenWaitUntil(()->{
            h.assertTrue(goal.phase()==NestingGoal.Phase.VISIT&&robin.reached(home)
                    &&home.equals(BlockPos.containing(robin.getLookControl().getWantedPosition())),
                    "unpaired robin looks into the placed hollow");
        }).thenExecute(()->{
            h.assertTrue(robin.nest()==null&&!NestClaims.claimed(level,home)
                    &&NestLedger.of(level).get(home,level.getGameTime())==null,"visit reserves no clutch");
            // Close the second air cell. Leave the bird's own cell and the hollow untouched.
            level.setBlockAndUpdate(sill.south(),Blocks.GLASS.defaultBlockState());
            h.assertFalse(BirdHomes.accessible(level,home,hollow,BirdEggs.Species.ROBIN),"no approach under the roof");
        }).thenExecuteAfter(5,()->{
            h.assertTrue(robin.isAlive()&&goal.phase()==NestingGoal.Phase.NONE,"blocked entrance ends the visit early");
            h.assertTrue(level.getBlockState(home)==hollow&&level.getBlockState(sill.above()).is(Blocks.OAK_LEAVES)
                    &&level.getBlockState(sill.south()).is(Blocks.GLASS),"house and hollow unchanged");
            robin.discard();
        }).thenSucceed();
    }
}
