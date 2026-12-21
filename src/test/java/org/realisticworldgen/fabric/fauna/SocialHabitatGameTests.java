package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Run the social and habitat scenarios in the full Fabric suite as well as isolated probes. */
public class SocialHabitatGameTests {
    @GameTest
    public void switchedLampIsReadFromTheCurrentRoostSection(GameTestHelper helper) {
        var level=helper.getLevel();
        var roost=helper.absolutePos(new BlockPos(3,3,3));
        var pos=roost.above(2);
        var saved=level.getBlockState(pos);
        var off=Blocks.REDSTONE_LAMP.defaultBlockState();
        var on=off.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT,true);
        try {
            // A small radius keeps the scan local to this fixture. Drive the lamp states directly.
            level.setBlock(pos,off,18);
            helper.assertFalse(CaveColony.lampNearby(level,roost,2),"an unpowered lamp is dark");
            level.setBlock(pos,on,18);
            helper.assertFalse(CaveColony.lampNearby(level,roost,1),"light beyond the alarm radius");
            helper.assertTrue(CaveColony.lampNearby(level,roost,2),"powered lamp on the boundary");
            level.setBlock(pos,off,18);
            helper.assertFalse(CaveColony.lampNearby(level,roost,2),"old lit palette entry cannot hold alarm");
        } finally {
            level.setBlock(pos,saved,18);
        }
        helper.succeed();
    }

    @GameTest(maxTicks=40)
    public void oilbirdsSettleAfterTheLampActuallySwitchesOff(GameTestHelper helper) {
        var level=helper.getLevel();
        var lamp=helper.absolutePos(new BlockPos(3,3,3));
        var power=lamp.below();
        var roost=lamp.above(2);
        var lit=net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT;
        // Only the probes leave the template. Always cross a chunk and a section, even at negative origins.
        int dx=(lamp.getX()&15)<8?-1:1,dy=(lamp.getY()&15)<8?-1:1;
        var across=lamp.offset(8*dx,0,0);
        var vertical=lamp.offset(0,8*dy,0);
        var control=lamp.offset(0,0,(lamp.getZ()&15)<8?2:-2);
        var cells=java.util.List.of(lamp.above(),lamp,power,control,control.below());
        var saved=cells.stream().map(level::getBlockState).toList();
        var watcher=helper.makeMockServerPlayerInLevel();
        watcher.snapTo(Vec3.atCenterOf(helper.absolutePos(new BlockPos(1,2,1))));
        var flock=CaveColonyContent.OILBIRDS.create(level,EntitySpawnReason.COMMAND);
        flock.snapTo(Vec3.atCenterOf(roost));
        flock.setSilent(true);
        flock.roostHere(); // A display-only summon never scans for lamps.
        // Drive the unregistered flock ourselves. Vanilla schedules the real lamp tick.
        Runnable clean=()->{
            flock.discard();
            level.getServer().getPlayerList().remove(watcher);
            for(int i=0;i<cells.size();i++)level.setBlock(cells.get(i),saved.get(i),18);
        };
        long start=level.getDefaultClockTime();
        try {
            helper.setTime(6000);
            level.setBlockAndUpdate(lamp,Blocks.REDSTONE_LAMP.defaultBlockState());
            // Give the flock an existing nest so settling cannot claim a new ledge.
            level.setBlock(lamp.above(),CaveColonyContent.NEST.defaultBlockState(),18);
            helper.assertFalse(CaveColony.lampNearby(level,roost,8),"dark chamber");
            level.setBlockAndUpdate(power,Blocks.REDSTONE_BLOCK.defaultBlockState());
            helper.assertTrue(level.getBlockState(lamp).getValue(lit),"real redstone lights the lamp");
            helper.assertTrue(CaveColony.lampNearby(level,across,8),"oilbird boundary across chunk");
            helper.assertFalse(CaveColony.lampNearby(level,across,6),"outside bat reach");
            helper.assertTrue(CaveColony.lampNearby(level,vertical,8),"inclusive section boundary");
            helper.assertFalse(CaveColony.lampNearby(level,vertical.east(),8),"squared distance 65");
            helper.assertTrue(CaveColony.lampNearby(level,lamp.offset(1,7*dy,0),8),"squared distance 50");
            flock.serverStep();
            helper.assertTrue(!flock.isRemoved()&&flock.mode()==BirdFlock.Mode.WHEEL,"daytime flush");
            level.setBlockAndUpdate(power,Blocks.AIR.defaultBlockState());
            helper.assertTrue(level.getBlockState(lamp).getValue(lit),"lamp stays lit during the shutoff delay");
            helper.assertTrue(CaveColony.lampNearby(level,roost,8),"still shining while unpowered");
        } catch(RuntimeException|Error failure) {
            clean.run();
            throw failure;
        } finally {
            helper.setTime(start);
        }
        // On timeout, advance to the final assertion for a useful failure and cleanup.
        helper.startSequence().thenWaitUntil(()->{
            var state=level.getBlockState(lamp);
            helper.assertTrue(helper.getTick()>=20||!state.is(Blocks.REDSTONE_LAMP)||!state.getValue(lit),
                    "waiting for scheduled lamp tick");
        }).thenExecute(()->{
            long clock=level.getDefaultClockTime();
            try {
                helper.setTime(6000);
                var state=level.getBlockState(lamp);
                helper.assertTrue(state.is(Blocks.REDSTONE_LAMP)&&!state.getValue(lit),"lamp still installed and dark");
                // Check on the first dark sample. Never retry a stale positive.
                helper.assertFalse(CaveColony.lampNearby(level,roost,8),"no stale light");
                for(int tick=1;tick<=80;tick++) {
                    flock.tickCount++;
                    flock.serverStep();
                    var expected=tick<80?BirdFlock.Mode.WHEEL:BirdFlock.Mode.ROOST;
                    helper.assertTrue(!flock.isRemoved()&&flock.mode()==expected,"oilbird recovery step "+tick);
                }
                // Keep the palette positive with a second real lamp in the same section, squared distance 68.
                level.setBlockAndUpdate(control,Blocks.REDSTONE_LAMP.defaultBlockState());
                level.setBlockAndUpdate(control.below(),Blocks.REDSTONE_BLOCK.defaultBlockState());
                helper.assertTrue(level.getBlockState(control).getValue(lit),"live palette control");
                helper.assertFalse(CaveColony.lampNearby(level,across,8),"no old light across chunk");
                helper.assertFalse(CaveColony.lampNearby(level,vertical,8),"no old light across section");
            } finally {
                helper.setTime(clock);
                clean.run();
            }
        }).thenSucceed();
    }

    @GameTest
    public void jacanasBalanceOnPlainAndFloweringPads(GameTestHelper helper) {
        var pads=new java.util.ArrayList<BlockState>();
        pads.add(Blocks.LILY_PAD.defaultBlockState());
        var flower=BuiltInRegistries.BLOCK.getOptional(Identifier.fromNamespaceAndPath("realistic_worldgen","flowering_lily_pad"));
        if(net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("cheesefries_worldgen"))
            helper.assertTrue(flower.isPresent(),"paired water lilies registered");
        flower.ifPresent(block->pads.addAll(block.getStateDefinition().getPossibleStates()));
        var level=helper.getLevel();
        var bank=helper.absolutePos(new BlockPos(1,3,3));
        var cells=new java.util.ArrayList<BlockPos>();
        for(var pos:BlockPos.betweenClosed(bank.below(),bank.east(5).above()))cells.add(pos.immutable());
        var saved=cells.stream().map(level::getBlockState).toList();
        try {
            for(var state:pads)for(int trial=0;trial<4;trial++) {
                boolean chick=trial%2==1;
                int gap=trial<2?5:trial==2?3:2;
                var pad=bank.east(gap);
                for(var cell:cells) {
                    var block=cell.getY()==bank.getY()-1?(cell.equals(bank.below())?Blocks.CLAY:Blocks.WATER):Blocks.AIR;
                    level.setBlock(cell,block.defaultBlockState(),18);
                }
                level.setBlock(pad,state,18);
                var bird=JacanaContent.TYPE.create(level,EntitySpawnReason.COMMAND);
                try {
                    bird.setBaby(chick);
                    bird.snapTo(Vec3.atBottomCenterOf(bank));
                    bird.move(MoverType.SELF,new Vec3(0,-.08,0));
                    helper.assertTrue(bird.onGround(),"grounded on bank");
                    var hop=bird.getGoalSelector().getAvailableGoals().stream().filter(g->g.getPriority()==5)
                            .findFirst().orElseThrow().getGoal();
                    helper.assertFalse(bird.spreadingToes(),"ordinary bank");
                    helper.assertTrue(hop.canUse(),"hop to "+state);
                    hop.start();
                    // Drive the actual goal and vanilla travel, including the raised lip and gravity.
                    int steps=0;
                    while(!bird.onGround()||!bird.blockPosition().equals(pad)) {
                        helper.assertTrue(++steps<=44&&hop.canContinueToUse(),"crossing cut short "+gap+" chick="+chick+" at "+bird.position());
                        hop.tick();
                        if(steps==1)helper.assertTrue(bird.flying()!=chick&&bird.getDeltaMovement().x>0,"adult flutters, chick steps");
                        helper.assertTrue(bird.getDeltaMovement().horizontalDistance()<=(chick?.16:.25)+1e-6,"speed cap");
                        bird.travel(Vec3.ZERO);
                        helper.assertFalse(bird.horizontalCollision,"hit the pad rim on step "+steps);
                    }
                    helper.assertTrue(Math.abs(bird.getY()-pad.getY()-1.5/16)<1e-6,"feet on pad surface");
                    helper.assertTrue(bird.getDeltaMovement().horizontalDistance()<1e-6,"brake on the leaf");
                    if(chick&&gap==5)helper.assertTrue(steps>23,"exercise full chick transit");
                    hop.tick();
                    helper.assertTrue(hop.canContinueToUse()&&!bird.flying()&&bird.spreadingToes(),"balance on "+state);
                    helper.assertTrue(level.getBlockState(pad)==state,"intact pad and flower");
                    if(trial<2) {
                        for(int i=1;i<16;i++) {
                            helper.assertTrue(hop.canContinueToUse(),"short landing pause "+i);
                            hop.tick();
                            bird.travel(Vec3.ZERO);
                        }
                    } else if(chick)level.setBlock(pad.above(),Blocks.STONE.defaultBlockState(),18);
                    else level.setBlock(pad.below(),Blocks.AIR.defaultBlockState(),18);
                    helper.assertFalse(hop.canContinueToUse(),"timeout, lost support or blocked headroom "+trial);
                    var shove=new Vec3(.17,.1,0);
                    bird.setDeltaMovement(shove);
                    hop.stop();
                    helper.assertTrue(bird.getDeltaMovement().equals(shove),"leave external movement intact");
                    if(trial<2) {
                        bird.snapTo(Vec3.atBottomCenterOf(bank));
                        bird.setOnGround(true);
                        helper.assertFalse(hop.canUse(),"no immediate repeat on intact pad");
                    }
                } finally {bird.discard();}
            }
        } finally {
            for(int i=0;i<cells.size();i++)level.setBlock(cells.get(i),saved.get(i),18);
        }
        helper.succeed();
    }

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
