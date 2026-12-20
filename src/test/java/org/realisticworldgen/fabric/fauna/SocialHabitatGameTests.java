package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.Vec3;

/** Run the social and habitat scenarios in the full Fabric suite as well as isolated probes. */
public class SocialHabitatGameTests {
    @GameTest
    public void bucketedSeahorseCanRejoinItsMate(GameTestHelper helper) {
        var level=helper.getLevel();
        var type=SeahorseContent.SEAHORSE;
        var first=type.create(level,EntitySpawnReason.COMMAND);
        var mate=type.create(level,EntitySpawnReason.COMMAND);
        var released=type.create(level,EntitySpawnReason.BUCKET);
        var at=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2,2,2)));
        first.snapTo(at);
        mate.snapTo(at.add(1,0,0));
        released.snapTo(at);
        var previous=new CompoundTag();
        previous.putLong("LastGreet",7L);
        previous.putBoolean("Male",true);
        first.loadFromBucketTag(previous);
        mate.setMale(false);
        try {
            helper.assertTrue(level.addFreshEntity(first)&&level.addFreshEntity(mate),"two seahorses");
            helper.assertTrue(first.bond(mate)&&mate.partner()==first,"original pair");
            var bucket=first.getBucketItemStack();
            first.saveToBucketTag(bucket);
            helper.assertTrue(mate.partner()==first,"saving alone leaves the pair intact");
            first.discard();
            helper.assertFalse(mate.paired(),"no stale partner after capture");
            helper.assertFalse(mate.bond(first),"removed body cannot bond");
            released.loadFromBucketTag(bucket.get(DataComponents.BUCKET_ENTITY_DATA).copyTag());
            released.setFromBucket(true);
            helper.assertTrue(level.addFreshEntity(released)&&!first.getUUID().equals(released.getUUID()),"fresh entity");
            helper.assertTrue(released.lastGreetDay()==7L,"greeting day preserved");
            helper.assertTrue(released.bond(mate)&&mate.partner()==released&&released.partner()==mate,"reunited pair");
        } finally {
            if(!first.isRemoved())first.discard();
            released.discard();
            mate.discard();
        }
        helper.succeed();
    }

    @GameTest public void craneHandlesCancelledInvitation(GameTestHelper helper) { SocialHabitatChecks.craneHandlesCancelledInvitation(helper); }
    @GameTest public void craneIgnoresRemovedPartner(GameTestHelper helper) { SocialHabitatChecks.craneIgnoresRemovedPartner(helper); }
    @GameTest public void craneRespectsExistingPair(GameTestHelper helper) { SocialHabitatChecks.craneRespectsExistingPair(helper); }
    @GameTest public void craneAcceptsLiveInvitation(GameTestHelper helper) { SocialHabitatChecks.craneAcceptsLiveInvitation(helper); }
    @GameTest public void kingfisherSitsAfterMateLeaves(GameTestHelper helper) { SocialHabitatChecks.kingfisherSitsAfterMateLeaves(helper); }
    @GameTest public void kingfisherCannotBeRelievedByDeadMate(GameTestHelper helper) { SocialHabitatChecks.kingfisherCannotBeRelievedByDeadMate(helper); }
    @GameTest public void kingfisherWaitsForLiveMateToLay(GameTestHelper helper) { SocialHabitatChecks.kingfisherWaitsForLiveMateToLay(helper); }
    @GameTest public void kingfisherRejectsUnrelatedMateId(GameTestHelper helper) { SocialHabitatChecks.kingfisherRejectsUnrelatedMateId(helper); }
    @GameTest public void kingfisherLetsLiveMateSit(GameTestHelper helper) { SocialHabitatChecks.kingfisherLetsLiveMateSit(helper); }
    @GameTest public void meerkatKeepsWarrenOnReload(GameTestHelper helper) { SocialHabitatChecks.meerkatKeepsWarrenOnReload(helper); }
    @GameTest public void meerkatKeepsMealTimeOnReload(GameTestHelper helper) { SocialHabitatChecks.meerkatKeepsMealTimeOnReload(helper); }
    @GameTest public void meerkatForgetsMissingWarren(GameTestHelper helper) { SocialHabitatChecks.meerkatForgetsMissingWarren(helper); }
    @GameTest public void meerkatForgetsMissingOwner(GameTestHelper helper) { SocialHabitatChecks.meerkatForgetsMissingOwner(helper); }
    @GameTest public void meerkatReplacesDepartedFounder(GameTestHelper helper) { SocialHabitatChecks.meerkatReplacesDepartedFounder(helper); }
    @GameTest public void meerkatReplacesDeadFounder(GameTestHelper helper) { SocialHabitatChecks.meerkatReplacesDeadFounder(helper); }
    @GameTest public void meerkatDropsFormerWarrenMarker(GameTestHelper helper) { SocialHabitatChecks.meerkatDropsFormerWarrenMarker(helper); }
    @GameTest public void meerkatEmergesWhenSoilIsGone(GameTestHelper helper) { SocialHabitatChecks.meerkatEmergesWhenSoilIsGone(helper); }
    @GameTest public void meerkatEmergesWhenWarrenMoves(GameTestHelper helper) { SocialHabitatChecks.meerkatEmergesWhenWarrenMoves(helper); }
    @GameTest public void meerkatStaysInIntactBurrow(GameTestHelper helper) { SocialHabitatChecks.meerkatStaysInIntactBurrow(helper); }
    @GameTest public void meerkatAvoidsASealedEntrance(GameTestHelper helper) { SocialHabitatChecks.meerkatAvoidsASealedEntrance(helper); }
    @GameTest public void giraffeLosesDepartedPlayer(GameTestHelper helper) { SocialHabitatChecks.giraffeLosesDepartedPlayer(helper); }
    @GameTest public void giraffeLosesRemovedPlayer(GameTestHelper helper) { SocialHabitatChecks.giraffeLosesRemovedPlayer(helper); }
    @GameTest public void giraffeKeepsNewProvoker(GameTestHelper helper) { SocialHabitatChecks.giraffeKeepsNewProvoker(helper); }
    @GameTest public void giraffeKicksNearbyAttacker(GameTestHelper helper) { SocialHabitatChecks.giraffeKicksNearbyAttacker(helper); }
    @GameTest public void sableLosesDepartedVisitor(GameTestHelper helper) { SocialHabitatChecks.sableLosesDepartedVisitor(helper); }
    @GameTest public void sableLosesRemovedVisitor(GameTestHelper helper) { SocialHabitatChecks.sableLosesRemovedVisitor(helper); }
    @GameTest public void sableFollowsLatestFriend(GameTestHelper helper) { SocialHabitatChecks.sableFollowsLatestFriend(helper); }
    @GameTest public void sableResumesTrustAfterReload(GameTestHelper helper) { SocialHabitatChecks.sableResumesTrustAfterReload(helper); }
    @GameTest public void sableKeepsFeedIntervalAfterReload(GameTestHelper helper) { SocialHabitatChecks.sableKeepsFeedIntervalAfterReload(helper); }
    @GameTest public void sableFollowsNearbyFriend(GameTestHelper helper) { SocialHabitatChecks.sableFollowsNearbyFriend(helper); }
}
