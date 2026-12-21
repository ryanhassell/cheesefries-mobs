package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;

/** Exercise interruptions in the full suite as well as in the focused scenario runner. */
public class HuntInterruptionGameTests {
    @GameTest public void manedWolfListensToGrassWithoutChasingTheWalker(GameTestHelper helper) {
        var level=helper.getLevel();
        var bed=new BlockPos(1,2,2);
        var patch=bed.east(4);
        helper.setBlock(bed.below(),Blocks.GRASS_BLOCK);
        helper.setBlock(patch.below(),Blocks.GRASS_BLOCK);
        var wolf=ManedWolfContent.TYPE.create(level,EntitySpawnReason.COMMAND);
        wolf.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(bed)));
        wolf.setNoAi(true);
        helper.assertTrue(level.addFreshEntity(wolf),"wolf added");
        for(int i=0;i<2;i++) {wolf.tickCount++;wolf.aiStep();}
        wolf.setNoAi(false);
        wolf.setOnGround(true);
        var goal=wolf.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                .filter(ManedWolfRustle.class::isInstance).findFirst().orElseThrow();
        var player=helper.makeMockPlayer(GameType.SURVIVAL);
        player.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(patch)));
        player.setOnGround(true);
        player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.CHICKEN,2));
        var step=GameEvent.Context.of(player,Blocks.GRASS_BLOCK.defaultBlockState());
        level.gameEvent(GameEvent.STEP,player.position(),step);
        helper.assertFalse(goal.canUse(),"bare grass block");
        helper.setBlock(patch,Blocks.SHORT_GRASS);
        player.setShiftKeyDown(true);
        level.gameEvent(GameEvent.STEP,player.position(),step);
        helper.assertFalse(goal.canUse(),"sneaking");
        player.setShiftKeyDown(false);
        wolf.show(ManedWolf.Work.PEEK);
        level.gameEvent(GameEvent.STEP,player.position(),step);
        wolf.show(ManedWolf.Work.ROAM);
        helper.assertFalse(goal.canUse(),"a rustle during a hunt must not queue a second pose");
        level.gameEvent(GameEvent.STEP,player.position(),step);
        helper.assertTrue(goal.canUse(),"walk through grass");
        goal.start();
        goal.tick();
        helper.assertTrue(wolf.work()==ManedWolf.Work.LISTEN&&wolf.getNavigation().isDone(),"listen in place");
        helper.assertTrue(level.getBlockState(helper.absolutePos(patch)).is(Blocks.SHORT_GRASS)
                &&player.getMainHandItem().getCount()==2&&wolf.getTarget()==null,"grass, player and food left alone");
        wolf.setLeashedTo(player,false);
        helper.assertFalse(goal.canContinueToUse(),"new lead takes priority");
        goal.stop();
        helper.assertTrue(wolf.work()==ManedWolf.Work.ROAM,"pose released");
        helper.succeed();
    }

    @GameTest public void crayfishLeavesReplacedBait(GameTestHelper helper) {
        HuntInterruptionChecks.crayfishBait(helper,"swap");
    }
    @GameTest public void crayfishLosesDriftingBait(GameTestHelper helper) {
        HuntInterruptionChecks.crayfishBait(helper,"drift");
    }
    @GameTest public void crayfishSyncsBaitCount(GameTestHelper helper) {
        HuntInterruptionChecks.crayfishBait(helper,"normal");
    }
    @GameTest public void badgerStopsAtReplacedFloor(GameTestHelper helper) {
        HuntInterruptionChecks.badgerStopsAtReplacedFloor(helper);
    }
    @GameTest public void badgerYieldsDigToRival(GameTestHelper helper) {
        HuntInterruptionChecks.badgerYieldsDigToRival(helper);
    }
    @GameTest public void badgerCannotDigFromAfar(GameTestHelper helper) {
        HuntInterruptionChecks.badgerCannotDigFromAfar(helper);
    }
    @GameTest public void badgerStopsOnThreatDisplay(GameTestHelper helper) {
        HuntInterruptionChecks.badgerStopsOnThreatDisplay(helper);
    }
    @GameTest public void badgerFinishesDryDig(GameTestHelper helper) {
        HuntInterruptionChecks.badgerFinishesDryDig(helper);
    }
    @GameTest public void meerkatStopsAtReplacedFloor(GameTestHelper helper) {
        HuntInterruptionChecks.meerkatStopsAtReplacedFloor(helper);
    }
    @GameTest public void meerkatYieldsDigToRival(GameTestHelper helper) {
        HuntInterruptionChecks.meerkatYieldsDigToRival(helper);
    }
    @GameTest public void meerkatCannotDigFromAfar(GameTestHelper helper) {
        HuntInterruptionChecks.meerkatCannotDigFromAfar(helper);
    }
    @GameTest public void meerkatStopsOnAlarm(GameTestHelper helper) {
        HuntInterruptionChecks.meerkatStopsOnAlarm(helper);
    }
    @GameTest public void meerkatFinishesDryDig(GameTestHelper helper) {
        HuntInterruptionChecks.meerkatFinishesDryDig(helper);
    }
    @GameTest public void lionHandlesStopInsideDamage(GameTestHelper helper) {
        HuntInterruptionChecks.lionHandlesStopInsideDamage(helper);
    }
    @GameTest public void lionAbandonsPounceForAlarm(GameTestHelper helper) {
        HuntInterruptionChecks.lionAbandonsPounceForAlarm(helper);
    }
    @GameTest public void lionSkipsRemovedPrey(GameTestHelper helper) {
        HuntInterruptionChecks.lionSkipsRemovedPrey(helper);
    }
    @GameTest public void lionSharesRealKill(GameTestHelper helper) {
        HuntInterruptionChecks.lionSharesRealKill(helper);
    }
    @GameTest public void stalkHandlesStopInsideDamage(GameTestHelper helper) {
        HuntInterruptionChecks.stalkHandlesStopInsideDamage(helper);
    }
    @GameTest public void stalkCannotEatRemovedQuarry(GameTestHelper helper) {
        HuntInterruptionChecks.stalkCannotEatRemovedQuarry(helper);
    }
    @GameTest public void stalkCannotClaimOtherDeath(GameTestHelper helper) {
        HuntInterruptionChecks.stalkCannotClaimOtherDeath(helper);
    }
    @GameTest public void stalkCancelsForAlarm(GameTestHelper helper) {
        HuntInterruptionChecks.stalkCancelsForAlarm(helper);
    }
    @GameTest public void stalkCancelsWhenHunterDies(GameTestHelper helper) {
        HuntInterruptionChecks.stalkCancelsWhenHunterDies(helper);
    }
    @GameTest public void stalkCooldownUsesGameTime(GameTestHelper helper) {
        HuntInterruptionChecks.stalkCooldownUsesGameTime(helper);
    }
    @GameTest public void stalkRegistersRealKill(GameTestHelper helper) {
        HuntInterruptionChecks.stalkRegistersRealKill(helper);
    }
    @GameTest public void foxGetsCreditOnSelectorStop(GameTestHelper helper) {
        HuntInterruptionChecks.foxGetsCreditOnSelectorStop(helper);
    }
    @GameTest public void foxGetsCreditOnRunningTick(GameTestHelper helper) {
        HuntInterruptionChecks.foxGetsCreditOnRunningTick(helper);
    }
    @GameTest public void foxDoesNotEatUnloadedHare(GameTestHelper helper) {
        HuntInterruptionChecks.foxDoesNotEatUnloadedHare(helper);
    }
    @GameTest public void foxDoesNotEatAccidentalDeath(GameTestHelper helper) {
        HuntInterruptionChecks.foxDoesNotEatAccidentalDeath(helper);
    }
    @GameTest public void foxPausesAfterTargetLoss(GameTestHelper helper) {
        HuntInterruptionChecks.foxPausesAfterTargetLoss(helper);
    }
    @GameTest public void foxPausesForNameTag(GameTestHelper helper) {
        HuntInterruptionChecks.foxPausesForNameTag(helper);
    }
    @GameTest public void foxPausesWhenUnableToPursue(GameTestHelper helper) {
        HuntInterruptionChecks.foxPausesWhenUnableToPursue(helper);
    }
    @GameTest public void foxKeepsReplacementTarget(GameTestHelper helper) {
        HuntInterruptionChecks.foxKeepsReplacementTarget(helper);
    }
    @GameTest public void foxEndsLongChase(GameTestHelper helper) {
        HuntInterruptionChecks.foxEndsLongChase(helper);
    }
    @GameTest public void hornbillLeavesRemovedBranch(GameTestHelper helper) {
        HuntInterruptionChecks.hornbillLeavesRemovedBranch(helper);
    }
    @GameTest public void hornbillLosesNestBeforePass(GameTestHelper helper) {
        HuntInterruptionChecks.hornbillLosesNestBeforePass(helper);
    }
    @GameTest public void hornbillStopsForLead(GameTestHelper helper) {
        HuntInterruptionChecks.hornbillStopsForLead(helper);
    }
    @GameTest public void hornbillStopsForInjury(GameTestHelper helper) {
        HuntInterruptionChecks.hornbillStopsForInjury(helper);
    }
    @GameTest public void hornbillKeepsPickedFruit(GameTestHelper helper) {
        HuntInterruptionChecks.hornbillKeepsPickedFruit(helper);
    }
    @GameTest public void hornbillDeliversOneFruit(GameTestHelper helper) {
        HuntInterruptionChecks.hornbillDeliversOneFruit(helper);
    }
    @GameTest public void hummingbirdLosesFlowerInFlight(GameTestHelper helper) {
        HuntInterruptionChecks.hummingbirdLosesFlowerInFlight(helper);
    }
    @GameTest public void hummingbirdLosesFlowerWhileSipping(GameTestHelper helper) {
        HuntInterruptionChecks.hummingbirdLosesFlowerWhileSipping(helper);
    }
    @GameTest public void hummingbirdLeavesRivalBloom(GameTestHelper helper) {
        HuntInterruptionChecks.hummingbirdLeavesRivalBloom(helper);
    }
    @GameTest public void hummingbirdStopsAfterDisplacement(GameTestHelper helper) {
        HuntInterruptionChecks.hummingbirdStopsAfterDisplacement(helper);
    }
    @GameTest public void hummingbirdStopsOnBoat(GameTestHelper helper) {
        HuntInterruptionChecks.hummingbirdStopsOnBoat(helper);
    }
    @GameTest public void hummingbirdFinishesRealVisit(GameTestHelper helper) {
        HuntInterruptionChecks.hummingbirdFinishesRealVisit(helper);
    }
    @GameTest public void pikaInspectsHeldFlower(GameTestHelper helper) {
        HuntInterruptionChecks.pikaInspectsHeldFlower(helper);
    }
    @GameTest public void pikaRefusesReplacedFlower(GameTestHelper helper) {
        HuntInterruptionChecks.pikaRefusesReplacedFlower(helper);
    }
    @GameTest public void pikaAbandonsLostCache(GameTestHelper helper) {
        HuntInterruptionChecks.pikaAbandonsLostCache(helper);
    }
    @GameTest public void pikaCannotFinishOnLead(GameTestHelper helper) {
        HuntInterruptionChecks.pikaCannotFinishOnLead(helper);
    }
    @GameTest public void pikaStopsWhenHurt(GameTestHelper helper) {
        HuntInterruptionChecks.pikaStopsWhenHurt(helper);
    }
    @GameTest public void pikaCannotFinishAfterStop(GameTestHelper helper) {
        HuntInterruptionChecks.pikaCannotFinishAfterStop(helper);
    }
    @GameTest public void pikaKeepsClippedSprig(GameTestHelper helper) {
        HuntInterruptionChecks.pikaKeepsClippedSprig(helper);
    }
    @GameTest public void gerenukStopsAtMissingLeaves(GameTestHelper helper) {
        HuntInterruptionChecks.gerenukStopsAtMissingLeaves(helper);
    }
    @GameTest public void gerenukStopsAtMissingTrunk(GameTestHelper helper) {
        HuntInterruptionChecks.gerenukStopsAtMissingTrunk(helper);
    }
    @GameTest public void gerenukStopsAtMissingFloor(GameTestHelper helper) {
        HuntInterruptionChecks.gerenukStopsAtMissingFloor(helper);
    }
    @GameTest public void gerenukStopsAtBlockedGap(GameTestHelper helper) {
        HuntInterruptionChecks.gerenukStopsAtBlockedGap(helper);
    }
    @GameTest public void gerenukStopsWhenHurt(GameTestHelper helper) {
        HuntInterruptionChecks.gerenukStopsWhenHurt(helper);
    }
    @GameTest public void gerenukCannotBrowseAfterStop(GameTestHelper helper) {
        HuntInterruptionChecks.gerenukCannotBrowseAfterStop(helper);
    }
    @GameTest public void gerenukFinishesValidBite(GameTestHelper helper) {
        HuntInterruptionChecks.gerenukFinishesValidBite(helper);
    }
    @GameTest public void dipperIgnoresTickAfterStop(GameTestHelper helper) {
        HuntInterruptionChecks.dipperIgnoresTickAfterStop(helper);
    }
    @GameTest public void dipperKeepsItsOnlySpot(GameTestHelper helper) {
        HuntInterruptionChecks.dipperKeepsItsOnlySpot(helper);
    }
    @GameTest public void dipperLeavesRivalSpot(GameTestHelper helper) {
        HuntInterruptionChecks.dipperLeavesRivalSpot(helper);
    }
    @GameTest public void dipperStopsOnDryBed(GameTestHelper helper) {
        HuntInterruptionChecks.dipperStopsOnDryBed(helper);
    }
    @GameTest public void dipperStopsForInjury(GameTestHelper helper) {
        HuntInterruptionChecks.dipperStopsForInjury(helper);
    }
    @GameTest public void dipperStopsAfterAgeChange(GameTestHelper helper) {
        HuntInterruptionChecks.dipperStopsAfterAgeChange(helper);
    }
    @GameTest public void dipperKeepsBoatPosition(GameTestHelper helper) {
        HuntInterruptionChecks.dipperKeepsBoatPosition(helper);
    }
    @GameTest public void dipperStopsFlyingToDryBed(GameTestHelper helper) {
        HuntInterruptionChecks.dipperStopsFlyingToDryBed(helper);
    }
    @GameTest public void dipperKeepsEscapeFlight(GameTestHelper helper) {
        HuntInterruptionChecks.dipperKeepsEscapeFlight(helper);
    }
    @GameTest public void dipperReturnsFromRiverbed(GameTestHelper helper) {
        HuntInterruptionChecks.dipperReturnsFromRiverbed(helper);
    }
    @GameTest public void lynxHuntRestUsesGameTime(GameTestHelper helper) {
        HuntInterruptionChecks.lynxHuntRestUsesGameTime(helper);
    }
    @GameTest public void lynxStopsAtMissingCover(GameTestHelper helper) {
        HuntInterruptionChecks.lynxStopsAtMissingCover(helper);
    }
    @GameTest public void lynxLeavesMissingCover(GameTestHelper helper) {
        HuntInterruptionChecks.lynxLeavesMissingCover(helper);
    }
    @GameTest public void lynxLeavesMissingGround(GameTestHelper helper) {
        HuntInterruptionChecks.lynxLeavesMissingGround(helper);
    }
    @GameTest public void lynxLeavesRivalClaim(GameTestHelper helper) {
        HuntInterruptionChecks.lynxLeavesRivalClaim(helper);
    }
    @GameTest public void lynxLosesConcealmentWhenMoved(GameTestHelper helper) {
        HuntInterruptionChecks.lynxLosesConcealmentWhenMoved(helper);
    }
    @GameTest public void kittenCannotKeepAmbushing(GameTestHelper helper) {
        HuntInterruptionChecks.kittenCannotKeepAmbushing(helper);
    }
    @GameTest public void lynxKeepsIntactCover(GameTestHelper helper) {
        HuntInterruptionChecks.lynxKeepsIntactCover(helper);
    }
}
