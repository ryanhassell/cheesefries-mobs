package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityProcessor;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.bird.BirdBurrowBlock;
import org.realisticworldgen.fabric.bird.BirdContent;
import org.realisticworldgen.fabric.bird.BirdEggs;
import org.realisticworldgen.fabric.bird.NestClaims;
import org.realisticworldgen.fabric.bird.NestingGoal;
import org.realisticworldgen.fabric.mob.Sett;
import org.realisticworldgen.fabric.mob.SettGoal;
import org.realisticworldgen.fabric.mob.Tell;

import java.util.List;

/** Independent scenarios for a Fabric GameTest world. Each public check takes its own helper. */
public final class SocialHabitatChecks {
    private SocialHabitatChecks() {}

    public static void craneHandlesCancelledInvitation(GameTestHelper helper) {dance(helper,"cancel");}
    public static void craneIgnoresRemovedPartner(GameTestHelper helper) {dance(helper,"removed");}
    public static void craneRespectsExistingPair(GameTestHelper helper) {dance(helper,"taken");}
    public static void craneAcceptsLiveInvitation(GameTestHelper helper) {dance(helper,"pair");}

    private static void dance(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var at=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2,1,3)));
        var first=CraneContent.TYPE.create(level,EntitySpawnReason.NATURAL);
        var second=CraneContent.TYPE.create(level,EntitySpawnReason.NATURAL);
        var third=CraneContent.TYPE.create(level,EntitySpawnReason.NATURAL);
        first.snapTo(at);
        second.snapTo(at.add(2,0,0));
        third.snapTo(at.add(4,0,0));
        for(var crane:List.of(first,second,third))crane.setOnGround(true);
        var offer=first.displayGoal();
        var accept=second.displayGoal();
        var rival=third.displayGoal();
        helper.assertTrue(level.addFreshEntity(second),"partner nearby");
        try {
            helper.assertTrue(offer.canUse(),"dance partner selected");
            if(change.equals("taken")) {
                helper.assertTrue(rival.canUse(),"other crane selected the same bird");
                rival.start();
                offer.start();
                helper.assertTrue(rival.canContinueToUse(),"existing pair preserved");
                helper.assertFalse(offer.canContinueToUse(),"late offer withdrawn");
            } else {
                offer.start();
                if(change.equals("removed")) {
                    first.discard();
                    helper.assertFalse(accept.canUse(),"missing partner cannot start a dance");
                } else {
                    helper.assertTrue(accept.canUse(),"invitation received");
                    if(change.equals("cancel"))offer.stop();
                    accept.start();
                    accept.tick();
                    helper.assertTrue(accept.canContinueToUse()==change.equals("pair"),"invitation rechecked at start");
                }
            }
        } finally {
            offer.stop();accept.stop();rival.stop();
            second.discard();
        }
        helper.succeed();
    }

    public static void kingfisherSitsAfterMateLeaves(GameTestHelper helper) {clutch(helper,"left");}
    public static void kingfisherCannotBeRelievedByDeadMate(GameTestHelper helper) {clutch(helper,"dead");}
    public static void kingfisherWaitsForLiveMateToLay(GameTestHelper helper) {clutch(helper,"absent");}
    public static void kingfisherRejectsUnrelatedMateId(GameTestHelper helper) {clutch(helper,"wrong");}
    public static void kingfisherLetsLiveMateSit(GameTestHelper helper) {clutch(helper,"pair");}

    private static void clutch(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,3,3));
        boolean full=!change.equals("absent")&&!change.equals("wrong");
        level.setBlockAndUpdate(at,BirdContent.BIRD_BURROW.defaultBlockState()
                .setValue(BirdBurrowBlock.FACING,Direction.EAST)
                .setValue(BirdBurrowBlock.SPECIES,BirdEggs.Species.KINGFISHER)
                .setValue(BirdBurrowBlock.EGGS,full?4:0));
        var bird=FaunaTwoContent.KINGFISHER.create(level,EntitySpawnReason.NATURAL);
        var mate=FaunaTwoContent.KINGFISHER.create(level,EntitySpawnReason.NATURAL);
        var stray=EntityTypes.FOX.create(level,EntitySpawnReason.NATURAL);
        bird.snapTo(Vec3.atBottomCenterOf(at.east()));
        mate.snapTo(bird.position());
        stray.snapTo(bird.position());
        var partner=change.equals("wrong")?stray:mate;
        helper.assertTrue(level.addFreshEntity(partner),"mate reference resolves");
        bird.setMate(partner.getUUID());
        bird.setNest(at);
        var goal=new NestingGoal(bird,bird);
        try {
            goal.start();
            goal.tick();
            helper.assertTrue(goal.phase()==NestingGoal.Phase.LAY,"standing nest found");
            if(change.equals("left")||change.equals("absent"))mate.discard();
            for(int i=0;i<NestingGoal.LOOK_EVERY/4;i++)goal.tick();
            if(full) {
                helper.assertTrue(goal.phase()==NestingGoal.Phase.SIT,"full clutch ready for incubation");
                mate.setNest(at);
                mate.setSitting(true);
                if(change.equals("dead"))mate.setHealth(0);
                goal.tick();
                helper.assertTrue(bird.sitting()!=change.equals("pair"),"only a living mate can relieve the sitter");
            } else helper.assertTrue(level.getBlockState(at).getValue(BirdBurrowBlock.EGGS)==0,
                    "no egg laid without a living mate of the same species");
        } finally {
            goal.stop();
            NestClaims.release(level,at,bird.getUUID(),partner.getUUID());
            partner.discard();
        }
        helper.succeed();
    }

    private static Sett.Site warren(BlockPos at) {
        return new Sett.Site(at,List.of(new Sett.Mouth(at.below(),Direction.UP)),true);
    }

    public static void meerkatKeepsWarrenOnReload(GameTestHelper helper) {home(helper,"reload");}
    public static void meerkatKeepsMealTimeOnReload(GameTestHelper helper) {home(helper,"sated");}
    public static void meerkatForgetsMissingWarren(GameTestHelper helper) {home(helper,"clear");}
    public static void meerkatForgetsMissingOwner(GameTestHelper helper) {home(helper,"owner");}
    public static void meerkatReplacesDepartedFounder(GameTestHelper helper) {home(helper,"moved");}
    public static void meerkatReplacesDeadFounder(GameTestHelper helper) {home(helper,"dead");}
    public static void meerkatDropsFormerWarrenMarker(GameTestHelper helper) {home(helper,"marker");}

    private static void home(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,2,3));
        level.setBlockAndUpdate(at.below(),Blocks.DIRT.defaultBlockState());
        var founder=MeerkatContent.MEERKAT.create(level,EntitySpawnReason.NATURAL);
        founder.snapTo(Vec3.atBottomCenterOf(at));
        founder.setSett(warren(at));
        helper.assertTrue(level.addFreshEntity(founder),"founder alive");
        try {
            founder.keepMouths(level);
            founder.sated(level.getGameTime()+MeerkatForageGoal.SATED_LIZARD);
            var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
            helper.assertTrue(founder.save(out),"warren recorded");
            var data=out.buildResult();
            var in=TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data);
            var copy=(Meerkat)EntityType.loadEntityRecursive(in,level,EntitySpawnReason.LOAD,EntityProcessor.NOP);
            helper.assertTrue(copy.sett().equals(warren(at))&&founder.getUUID().equals(copy.warrenOwner()),
                    "warren mouth and founder restored");
            switch(change) {
                case "marker"->{
                    var mouth=level.getEntitiesOfClass(BurrowMouth.class,founder.getBoundingBox().inflate(1),
                            hole->founder.getUUID().equals(hole.owner())).getFirst();
                    mouth.periodic();
                    helper.assertTrue(mouth.isAlive(),"active warren marked");
                    founder.setSett(warren(at.east(2)));
                    mouth.periodic();
                    helper.assertTrue(mouth.isRemoved(),"old warren marker released");
                }
                case "clear","owner"->{
                    if(change.equals("clear"))data.remove("Warren");
                    else data.getCompound("Warren").orElseThrow().remove("Owner");
                    copy.readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data));
                    helper.assertTrue(copy.warrenOwner()==null,"old founder cleared");
                    helper.assertTrue((copy.sett()==null)==change.equals("clear"),"only the current warren retained");
                }
                case "moved","dead"->{
                    var member=MeerkatContent.MEERKAT.create(level,EntitySpawnReason.NATURAL);
                    member.snapTo(founder.position());
                    member.readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data));
                    if(change.equals("moved"))founder.setSett(warren(at.east(2)));
                    else founder.setHealth(0);
                    member.keepMouths(level);
                    helper.assertTrue(member.getUUID().equals(member.warrenOwner()),"remaining member took over");
                }
                case "sated"->helper.assertTrue(copy.satedUntil()==founder.satedUntil(),"feeding cooldown retained");
                case "reload"->{}
                default->throw new IllegalArgumentException(change);
            }
        } finally {founder.discard();}
        helper.succeed();
    }

    public static void meerkatEmergesWhenSoilIsGone(GameTestHelper helper) {shelter(helper,"soil");}
    public static void meerkatEmergesWhenWarrenMoves(GameTestHelper helper) {shelter(helper,"move");}
    public static void meerkatStaysInIntactBurrow(GameTestHelper helper) {shelter(helper,"stay");}
    public static void meerkatAvoidsASealedEntrance(GameTestHelper helper) {shelter(helper,"sealed");}

    private static void shelter(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,2,3));
        level.setBlockAndUpdate(at.below(),Blocks.DIRT.defaultBlockState());
        var member=MeerkatContent.MEERKAT.create(level,EntitySpawnReason.NATURAL);
        member.snapTo(Vec3.atBottomCenterOf(at));
        member.setOnGround(true);
        member.setSett(warren(at));
        var goal=new SettGoal(member,MeerkatContent.settRules(),new SettGoal.Hooks() {
            @Override public boolean stay(net.minecraft.world.entity.PathfinderMob mob) {return true;}
        });
        try {
            if(change.equals("sealed")) {
                level.setBlockAndUpdate(at,Blocks.STONE.defaultBlockState());
                helper.assertFalse(goal.canUse(),"no entry through solid stone");
            } else {
                helper.assertTrue(goal.canUse(),"open burrow found");
                goal.start();
                // The fixture is at the mouth. Skip the random walking offset before driving the real sink ticks.
                goal.core().tick(level.getGameTime(),new SettGoal.Mood(0,false),true,()->true);
                for(int i=0;i<16;i++)goal.tick();
                helper.assertTrue(member.sink()>=.99F,"meerkat hidden");
                if(change.equals("soil"))level.setBlockAndUpdate(at.below(),Blocks.AIR.defaultBlockState());
                if(change.equals("move"))member.setSett(warren(at.east(2)));
                goal.tick();
                if(change.equals("stay"))helper.assertTrue(member.sink()>=.99F&&goal.canContinueToUse(),"still safe");
                else {
                    helper.assertFalse(goal.canContinueToUse(),"lost shelter ended the hiding goal");
                    helper.assertTrue(member.sink()==0,"hidden protection removed immediately");
                }
            }
        } finally {goal.stop();}
        helper.succeed();
    }

    private static ServerPlayer visitor(GameTestHelper helper) {
        var player=helper.makeMockServerPlayerInLevel();
        player.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1,2,3))));
        return player;
    }

    public static void giraffeLosesDepartedPlayer(GameTestHelper helper) {kick(helper,"depart");}
    public static void giraffeLosesRemovedPlayer(GameTestHelper helper) {kick(helper,"remove");}
    public static void giraffeKeepsNewProvoker(GameTestHelper helper) {kick(helper,"replace");}
    public static void giraffeKicksNearbyAttacker(GameTestHelper helper) {kick(helper,"stay");}

    private static void kick(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var player=change.equals("depart")?helper.makeMockServerPlayer(GameType.SURVIVAL):helper.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1,2,3))));
        var giraffe=GiraffeContent.GIRAFFE.create(level,EntitySpawnReason.COMMAND);
        giraffe.snapTo(player.position().add(2,0,0));
        giraffe.provoke(player);
        var goal=new GiraffeKickGoal(giraffe);
        boolean ready=false;
        for(int i=0;i<5&&!ready;i++)ready=goal.canUse();
        helper.assertTrue(ready,"adult giraffe responding to "+player.gameMode()+" attacker on "+level.getDifficulty());
        goal.start();
        try {
            for(int i=1;i<Tell.MIN;i++)goal.tick();
            var other=helper.makeMockPlayer(GameType.SURVIVAL);
            switch(change) {
                // Keep coordinates fixed to isolate the level check after a portal transfer.
                case "depart"->{
                    player.setPermanentlyInvulnerable(true);
                    ((ServerPlayer)player).setServerLevel(level.getServer().getLevel(Level.NETHER));
                }
                case "remove"->player.discard();
                case "replace"->giraffe.provoke(other);
                case "stay"->{}
                default->throw new IllegalArgumentException(change);
            }
            goal.tick();
            goal.stop();
            goal.stop();
            if(change.equals("replace"))helper.assertTrue(giraffe.provoker()==other,"second attacker retained");
            helper.assertTrue((giraffe.kickValue()<0)==change.equals("stay"),"only kick the original attacker still here");
        } finally {
            if(player.level()!=level)((ServerPlayer)player).setServerLevel(level);
        }
        helper.succeed();
    }

    public static void sableLosesDepartedVisitor(GameTestHelper helper) {follow(helper,"depart");}
    public static void sableLosesRemovedVisitor(GameTestHelper helper) {follow(helper,"remove");}
    public static void sableFollowsLatestFriend(GameTestHelper helper) {follow(helper,"replace");}
    public static void sableResumesTrustAfterReload(GameTestHelper helper) {follow(helper,"reload");}
    public static void sableKeepsFeedIntervalAfterReload(GameTestHelper helper) {follow(helper,"feed");}
    public static void sableFollowsNearbyFriend(GameTestHelper helper) {follow(helper,"stay");}

    private static void follow(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var player=visitor(helper);
        var sable=SmallFaunaContent.SABLE.create(level,EntitySpawnReason.COMMAND);
        sable.snapTo(player.position().add(5,0,0));
        var now=level.getGameTime();
        for(int i=Sable.TRUST_FULL-1;i>=0;i--)sable.trusted(player.getUUID(),now-i*Sable.FEED_GAP);
        if(change.equals("reload")||change.equals("feed")) {
            var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
            helper.assertTrue(sable.save(out),"trusted sable saved");
            var in=TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),out.buildResult());
            sable=(Sable)EntityType.loadEntityRecursive(in,level,EntitySpawnReason.LOAD,EntityProcessor.NOP);
            helper.assertTrue(sable.trustOf(player)==Sable.TRUST_FULL,"trust retained");
            if(change.equals("feed")) {
                var berries=new ItemStack(Items.SWEET_BERRIES,2);
                var giver=helper.makeMockPlayer(GameType.SURVIVAL);
                giver.setItemInHand(InteractionHand.MAIN_HAND,berries);
                sable.mobInteract(giver,InteractionHand.MAIN_HAND);
                helper.assertTrue(berries.getCount()==2,"reload cannot skip the feeding interval");
                helper.succeed();
                return;
            }
        }
        var goal=new SableGoals.FollowTrusted(sable);
        helper.assertTrue(goal.canUse(),"recent trusted visitor followed");
        goal.start();
        try {
            switch(change) {
                case "depart"->player.setServerLevel(level.getServer().getLevel(Level.NETHER));
                case "remove"->player.discard();
                case "replace"->{
                    var next=helper.makeMockPlayer(GameType.SURVIVAL);
                    for(int i=0;i<Sable.TRUST_FULL;i++)sable.trusted(next.getUUID(),now);
                }
                case "stay","reload"->{}
                default->throw new IllegalArgumentException(change);
            }
            goal.tick();
            boolean following=change.equals("stay")||change.equals("reload");
            helper.assertTrue(goal.canContinueToUse()==following,"only follow the current friend in this level");
            if(following) {
                long until=sable.followUntil;
                player.setShiftKeyDown(true);
                player.setDeltaMovement(Vec3.ZERO);
                player.setOnGround(true);
                sable.snapTo(player.position().add(2,0,0));
                sable.setOnGround(true);
                goal.tick();
                helper.assertTrue(sable.standingNow()&&sable.getNavigation().isDone(),"greet the crouching friend on arrival");
                var berries=new ItemStack(Items.SWEET_BERRIES,2);
                player.setItemInHand(InteractionHand.OFF_HAND,berries);
                goal.tick();
                helper.assertTrue(!sable.standingNow()&&!goal.canContinueToUse(),"putting out food ends the greeting");
                helper.assertTrue(berries.getCount()==2&&sable.followUntil==until,"no automatic feed or follow extension");
            }
            if(!following) {
                helper.assertTrue(sable.getNavigation().isDone(),"obsolete path stopped");
                helper.assertFalse(sable.getLookControl().isLookingAtTarget(),"no new look at the former visitor");
            }
        } finally {
            goal.stop();
            if(player.level()!=level)player.setServerLevel(level);
        }
        helper.succeed();
    }
}
