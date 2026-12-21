package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Drive the actual goal against the registered earthworm and its diet tag. */
public class NewtWormGameTests {
    @GameTest
    public void eftWaitsForContact(GameTestHelper helper) {meal(helper,false);}

    @GameTest
    public void playerCanCollectBaitBeforeTheSnap(GameTestHelper helper) {meal(helper,true);}

    private static void meal(GameTestHelper helper,boolean collect) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(2,2,2));
        var feet=Vec3.atBottomCenterOf(at);
        level.setBlockAndUpdate(at.below(),Blocks.GRASS_BLOCK.defaultBlockState());
        var eft=SmallFaunaContent.NEWT.create(level,EntitySpawnReason.COMMAND);
        var worm=SmallFaunaContent.EARTHWORM.create(level,EntitySpawnReason.COMMAND);
        eft.setStage(Newt.Stage.EFT);
        eft.snapTo(feet.x,feet.y,feet.z,0,0);
        eft.setOnGround(true);
        worm.snapTo(feet.add(0,0,.25));
        helper.assertTrue(level.addFreshEntity(worm),"placed a surfaced earthworm");
        var goal=eft.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                .filter(Newt.WormGoal.class::isInstance).findFirst().orElseThrow();
        eft.getRandom().setSeed(17838L);
        boolean ready=false;
        for(int i=0;i<240&&!ready;i++) {
            eft.tickCount+=Newt.SCAN_EVERY;
            ready=goal.canUse();
        }
        helper.assertTrue(ready,"diet permits the eft to spot a surfaced worm");
        goal.start();
        goal.tick();
        helper.assertTrue(worm.isPickable()&&eft.biteTicks(0)==0,"worm remains live during the approach");
        var player=helper.makeMockPlayer(GameType.SURVIVAL);
        player.snapTo(feet.add(1,0,0));
        helper.runAfterDelay(Newt.SNAP_TICK,()->{
            helper.assertTrue(worm.isPickable(),"no early meal");
            if(collect)worm.interact(player,InteractionHand.MAIN_HAND,worm.position());
            goal.tick();
            helper.assertTrue(!worm.isAlive()&&goal.canContinueToUse()!=collect,"only the successful hunter gulps");
            helper.assertTrue(player.getInventory().countItem(SmallFaunaContent.EARTHWORM_ITEM)==(collect?1:0),
                    "one outcome for the worm");
            goal.stop();
            helper.succeed();
        });
    }
}
