package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Sett;
import org.realisticworldgen.fabric.mob.SettGoal;
import org.realisticworldgen.fabric.mob.Spots;

public class BurrowSpoilGameTests {
    @GameTest
    public void marmotHidesAtTheMouthHeightAndReleasesAfterDisplacement(GameTestHelper helper) {
        var level=helper.getLevel();
        var floor=new BlockPos(4,3,3);
        var lip=helper.absolutePos(floor);
        var cell=lip.above();
        var entrance=new Sett.Mouth(lip,Direction.UP);
        helper.setBlock(floor,Blocks.COARSE_DIRT);
        helper.setBlock(floor.above(),Blocks.AIR);
        helper.setBlock(floor.above(2),Blocks.STONE);
        helper.setBlock(floor.west(),Blocks.AIR);
        helper.setBlock(floor.west().below(),Blocks.DIRT);
        helper.setBlock(floor.west(2).below(2),Blocks.DIRT);
        var marmot=MarmotContent.MARMOT.create(level,EntitySpawnReason.NATURAL);
        marmot.setSett(new Sett.Site(cell,java.util.List.of(entrance),true));
        var goal=marmot.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                .filter(SettGoal.class::isInstance).map(SettGoal.class::cast).findFirst().orElseThrow();
        marmot.snapTo(Vec3.atBottomCenterOf(cell.above(2)));
        marmot.mind().told(null,marmot.position());
        try {
            marmot.getRandom().setSeed(1);
            helper.assertTrue(goal.canUse(),"open mouth beneath a solid roof");
            goal.start();
            for(int i=0;i<10;i++) goal.tick();
            helper.assertTrue(marmot.burrowed()==0,"the roof two blocks above is not the mouth");
            goal.stop();

            helper.setBlock(floor.above(2),Blocks.AIR);
            var foot=Vec3.atBottomCenterOf(cell.west(2).below(2));
            marmot.snapTo(foot);
            marmot.getRandom().setSeed(1);
            helper.assertTrue(goal.canUse(),"mouth approached from two steps below");
            goal.start();
            // Supply the walk endpoint to isolate the goal's arrival check from pathfinding.
            marmot.snapTo(Vec3.atBottomCenterOf(cell));
            for(int i=0;i<10;i++) goal.tick();
            helper.assertTrue(goal.core().hidden()&&marmot.burrowed()==1,"the animal reached the real lip");
            marmot.snapTo(foot);
            goal.tick();
            helper.assertTrue(marmot.burrowed()==0&&marmot.position().equals(foot),"release in place");
            helper.assertFalse(Spots.Claims.of(level).held(cell,LooseSpots.HIDE,level.getGameTime()),"mouth claim released");
        } finally {
            goal.stop();
        }
        helper.succeed();
    }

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
