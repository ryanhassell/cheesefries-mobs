package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.bee.Bee;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.RaidNestGoal;
import org.realisticworldgen.fabric.mob.ShallowsCatchChecks;

import java.util.List;

/** Check bear foraging and interruptions at deterministic points during a catch or raid. */
public class BearRaidGameTests {
    private static final int OPEN=RaidNestGoal.PASSES*RaidNestGoal.PASS_TICKS;

    @GameTest
    public void interruptedCatchKeepsOtherFish(GameTestHelper helper) {
        ShallowsCatchChecks.interrupted(helper);
    }

    @GameTest
    public void cubCopiesTheSowWithoutHarvestingHerBush(GameTestHelper helper) {
        var level=helper.getLevel();
        var feet=helper.absolutePos(new BlockPos(3,3,3));
        var bush=feet.north();
        for(var p:List.of(feet,bush,feet.south(2))) level.setBlockAndUpdate(p.below(),Blocks.DIRT.defaultBlockState());
        var ripe=Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE,3);
        for(var type:List.of(BrownBearContent.BROWN_BEAR,BrownBearContent.BLACK_BEAR)) for(boolean picked:new boolean[]{false,true}) {
            level.setBlockAndUpdate(bush,ripe);
            var sow=type.create(level,EntitySpawnReason.COMMAND);
            sow.snapTo(Vec3.atBottomCenterOf(feet.south(2)));
            sow.setOnGround(true);
            var cub=type.create(level,EntitySpawnReason.COMMAND);
            cub.setBaby(true);
            cub.snapTo(Vec3.atBottomCenterOf(feet));
            cub.setOnGround(true);
            sow.adopt(cub);
            var lesson=cub.getGoalSelector().getAvailableGoals().stream()
                    .filter(w->w.getGoal() instanceof BrownBear.CubBerryGoal).findFirst().orElseThrow();
            sow.setDoing(MobBehaviour.Doing.BROWSE);
            helper.assertFalse(lesson.canUse(),"approach alone does not teach");
            sow.setDoingPhase(.1F);
            helper.assertTrue(lesson.canUse(),"mother feeding beside ripe fruit");
            lesson.start();
            for(int t=1;t<BrownBear.CubBerryGoal.CONTACT;t++) lesson.tick();
            helper.assertTrue(cub.phase()>0&&!cub.hasBerryFace(),"wait for contact");
            var finalBush=picked?ripe.setValue(SweetBerryBushBlock.AGE,1):ripe;
            if(picked) level.setBlockAndUpdate(bush,finalBush);
            lesson.tick();
            helper.assertTrue(cub.hasBerryFace()!=picked&&!cub.hasBerryPaws(),"only a ripe nose touch stains");
            helper.assertTrue(level.getBlockState(bush)==finalBush&&cub.blockPosition().equals(feet),"no second harvest or travel");
            lesson.stop();
            helper.assertFalse(lesson.canUse(),"rest between attempts");
        }
        helper.succeed();
    }

    @GameTest
    public void cubScentsTheSowsCombFromItsOwnSpot(GameTestHelper helper) {
        var level=helper.getLevel();
        var feet=helper.absolutePos(new BlockPos(2,2,2));
        var watch=feet.south(3);
        var site=feet.above(2);
        var keeper=helper.makeMockPlayer(GameType.SURVIVAL);
        keeper.snapTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(watch.east()));
        level.setBlockAndUpdate(feet.below(),Blocks.GRASS_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(watch.below(),Blocks.GRASS_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(watch.west().below(),Blocks.GRASS_BLOCK.defaultBlockState());
        var ripe=Blocks.BEE_NEST.defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL,5);
        for(var type:List.of(BrownBearContent.BROWN_BEAR,BrownBearContent.BLACK_BEAR)) {
            level.setBlockAndUpdate(site,ripe);
            var sow=type.create(level,EntitySpawnReason.COMMAND);
            var cub=type.create(level,EntitySpawnReason.COMMAND);
            sow.snapTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(feet));
            sow.setOnGround(true);
            cub.setAge(-1200);
            cub.snapTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(watch));
            cub.setOnGround(true);
            var start=cub.position();
            var goal=raid(sow);
            var scent=cub.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                    .filter(BrownBear.CubHoneyGoal.class::isInstance).findFirst().orElseThrow();
            helper.assertTrue(goal.canUse(),"full colony");
            goal.start();
            try {
                advance(goal,OPEN+1);
                helper.assertTrue(sow.isEatingComb()&&!scent.canUse(),"not a stranger's meal");
                sow.adopt(cub);
                level.setBlockAndUpdate(watch.above(),Blocks.OAK_LOG.defaultBlockState());
                helper.assertFalse(scent.canUse(),"low branch");
                level.setBlockAndUpdate(watch.above(),Blocks.AIR.defaultBlockState());
                helper.assertTrue(scent.canUse(),"nearby mother eating comb");
                scent.start();
                for(int i=0;i<38;i++) {
                    helper.assertTrue(scent.canContinueToUse(),"watching "+i);
                    scent.tick();
                    helper.assertTrue(cub.reared()==(i<25)&&cub.doing()==MobBehaviour.Doing.SNIFF,"lift and settle");
                }
                scent.stop();
                helper.assertFalse(scent.canUse()||cub.honeyed()||cub.hasHoneyPaws(),"one sniff and no extra harvest");
                helper.assertTrue(start.equals(cub.position())&&level.getBlockState(site)==ripe.setValue(BeehiveBlock.HONEY_LEVEL,0),
                        "neither approached nor struck the colony");
                var sibling=type.create(level,EntitySpawnReason.COMMAND);
                sibling.setAge(-1200);
                sibling.snapTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(watch.west()));
                sibling.setOnGround(true);
                sow.adopt(sibling);
                var other=sibling.new CubHoneyGoal();
                helper.assertTrue(other.canUse(),"sibling can watch independently");
                other.start();
                other.tick();
                sibling.tame(keeper);
                sibling.setOrderedToSit(true);
                other.tick();
                helper.assertTrue(!other.canContinueToUse()&&!sibling.reared()&&sibling.asleep()
                        &&sibling.isOrderedToSit(),"stay interrupts without waking the new companion");
            } finally {
                goal.stop();
                level.setBlockAndUpdate(watch.above(),Blocks.AIR.defaultBlockState());
                level.setBlockAndUpdate(site,Blocks.AIR.defaultBlockState());
            }
        }
        helper.succeed();
    }

    @GameTest
    public void groundedBearsUseTheReachableFaceBeforeWalkingDownToClimb(GameTestHelper helper) {
        var level=helper.getLevel();
        var base=helper.absolutePos(new BlockPos(3,2,3));
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        level.setBlockAndUpdate(base.below(),Blocks.GRASS_BLOCK.defaultBlockState());
        for(int i=0;i<=5;i++)level.setBlockAndUpdate(base.north().above(i),Blocks.OAK_LOG.defaultBlockState());
        for(var type:List.of(BrownBearContent.BROWN_BEAR,BrownBearContent.BLACK_BEAR))
            for(boolean pet:new boolean[]{false,true})for(int ledge:new int[]{0,2}) {
                var feet=ledge==0?base:base.south().above(ledge);
                var nest=base.above(3+ledge);
                var full=(ledge==0?Blocks.BEE_NEST:Blocks.BEEHIVE).defaultBlockState()
                        .setValue(BeehiveBlock.HONEY_LEVEL,5);
                level.setBlockAndUpdate(feet.below(),Blocks.GRASS_BLOCK.defaultBlockState());
                level.setBlockAndUpdate(nest,full);
                var animal=type.create(level,EntitySpawnReason.COMMAND);
                var start=net.minecraft.world.phys.Vec3.atBottomCenterOf(feet);
                animal.snapTo(start);
                animal.setOnGround(true);
                owner.snapTo(start.add(1,0,0));
                if(pet)animal.tame(owner);
                var goal=raid(animal);
                try {
                    helper.assertTrue(goal.canUse(),"full colony by an upright trunk");
                    goal.start();
                    advance(goal,OPEN-1);
                    helper.assertTrue(!animal.isTreeClimbing()&&animal.position().equals(start)
                            &&animal.getNavigation().isDone()&&!animal.honeyed()&&level.getBlockState(nest)==full,
                            "work from solid ground without a detour or an early reward");
                    goal.tick();
                    helper.assertTrue(animal.honeyed()&&animal.hasHoneyPaws()&&animal.isEatingComb()
                            &&level.getBlockState(nest)==full.setValue(BeehiveBlock.HONEY_LEVEL,0),
                            "last strike takes the comb on the ledge");
                } finally {
                    goal.stop();
                    level.setBlockAndUpdate(nest,Blocks.AIR.defaultBlockState());
                    if(ledge!=0)level.setBlockAndUpdate(feet.below(),Blocks.AIR.defaultBlockState());
                }
            }
        helper.succeed();
    }

    @GameTest
    public void blockedNestDoesNotMonopolizeHungryBears(GameTestHelper helper) {
        var level=helper.getLevel();
        var blocked=helper.absolutePos(new BlockPos(4,3,3));
        var open=blocked.west(2).south(3);
        var full=Blocks.BEE_NEST.defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL,5);
        level.setBlockAndUpdate(blocked,full);
        level.setBlockAndUpdate(blocked.west(),Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(blocked.west().below(),Blocks.STONE.defaultBlockState());
        var bear=hungry(level,blocked,BrownBearContent.BROWN_BEAR);
        var goal=raid(bear);
        try {
            helper.assertTrue(goal.canUse(),"nearest nest selected");
            goal.start();
            for(int i=0;i<RaidNestGoal.WALK_LIMIT&&goal.canContinueToUse();i++) {
                bear.tickCount++;
                goal.tick();
            }
            helper.assertFalse(goal.canContinueToUse()||bear.honeyed(),"blocked approach times out");
            goal.stop();
            bear.tickCount+=RaidNestGoal.LOOK_EVERY;
            helper.assertFalse(goal.canUse(),"do not immediately start another blocked approach");
            level.setBlockAndUpdate(open,full);
            bear.tickCount+=RaidNestGoal.LOOK_EVERY;
            helper.assertTrue(goal.canUse(),"second nest available");
            goal.start();
            advance(goal,OPEN);
            helper.assertTrue(bear.honeyed()&&level.getBlockState(blocked)==full
                    &&level.getBlockState(open)==full.setValue(BeehiveBlock.HONEY_LEVEL,0),
                    "timed-out nest must not monopolize the search");
        } finally {
            goal.stop();
            for(var pos:List.of(blocked,blocked.west(),blocked.west().below(),open))
                level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }

    @GameTest
    public void reopenedNestCanBeRaidedAfterRetryDelay(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(4,3,3));
        var full=Blocks.BEE_NEST.defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL,5);
        level.setBlockAndUpdate(at,full);
        level.setBlockAndUpdate(at.west(),Blocks.STONE.defaultBlockState());
        var bear=hungry(level,at,BrownBearContent.BLACK_BEAR);
        var goal=raid(bear);
        try {
            helper.assertTrue(goal.canUse(),"colony found");
            goal.start();
            advance(goal,RaidNestGoal.WALK_LIMIT);
            helper.assertFalse(goal.canContinueToUse()||bear.honeyed(),"tree inaccessible");
            goal.stop();
            level.setBlockAndUpdate(at.west(),Blocks.AIR.defaultBlockState());
            bear.tickCount+=RaidNestGoal.LOOK_EVERY;
            helper.assertFalse(goal.canUse(),"delay applies to this bear");
            helper.assertTrue(raid(hungry(level,at,BrownBearContent.BLACK_BEAR)).canUse(),"another bear may approach");
            bear.tickCount+=2*RaidNestGoal.WALK_LIMIT;
            helper.assertTrue(goal.canUse(),"bear tries again");
            goal.start();
            advance(goal,OPEN);
            helper.assertTrue(bear.hasHoneyPaws()&&bear.honeyed(),"comb reached on the second attempt");
        } finally {
            goal.stop();
            level.setBlockAndUpdate(at.west(),Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }

    @GameTest
    public void aStingDoesNotEraseAnUnrelatedThreat(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(4,3,3));
        var bear=hungry(level,at,BrownBearContent.BROWN_BEAR);
        var player=helper.makeMockPlayer(GameType.SURVIVAL);
        player.snapTo(bear.position().add(2,0,0));
        var bee=EntityTypes.BEE.create(level,EntitySpawnReason.COMMAND);
        bee.snapTo(bear.position().add(.5,0,0));
        helper.assertTrue(bear.hurtServer(level,player.damageSources().playerAttack(player),1)
                &&bear.getTarget()==player&&bear.angry(),"bear defending against player");
        helper.assertTrue(bear.hurtServer(level,bee.damageSources().sting(bee),2),"bee stung");
        helper.assertTrue(bear.getTarget()==player&&bear.angry(),"sting preserves original threat");
        helper.succeed();
    }

    @GameTest
    public void wildAiCompletesRaidThroughASting(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(4,3,3));
        for(int x=-4;x<=0;x++) for(int z=-1;z<=1;z++)
            level.setBlockAndUpdate(at.offset(x,-2,z),Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(at,Blocks.BEE_NEST.defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL,5));
        var bear=hungry(level,at,BrownBearContent.BROWN_BEAR);
        var bee=EntityTypes.BEE.create(level,EntitySpawnReason.COMMAND);
        bee.snapTo(bear.position().add(.25,0,0));
        // A sting knocks the bear out of reach. Allow its normal walking budget to return to the nest.
        try {
            for(int tick=1;tick<=OPEN+RaidNestGoal.WALK_LIMIT+1&&bear.doing()!=MobBehaviour.Doing.STUNG;tick++) {
                bear.tickCount=tick;
                bear.aiStep();
                helper.assertTrue(bear.getTarget()==null,"no retaliation against the bee");
                if(tick==RaidNestGoal.PASS_TICKS) {
                    helper.assertTrue(bear.doing()==MobBehaviour.Doing.RAID,"hungry animal chose hive");
                    helper.assertTrue(bear.hurtServer(level,bee.damageSources().sting(bee),1),"sting");
                }
            }
            helper.assertTrue(bear.honeyed()&&bear.doing()==MobBehaviour.Doing.STUNG,"returns to finish the raid");
        } finally {
            level.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }

    @GameTest
    public void honeyFromNestsAndHives(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(4,3,3));
        for(var type:List.of(BrownBearContent.BROWN_BEAR,BrownBearContent.BLACK_BEAR)) {
            for(var block:List.of(Blocks.BEE_NEST,Blocks.BEEHIVE)) {
                var full=block.defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL,5).setValue(BeehiveBlock.FACING,Direction.SOUTH);
                level.setBlockAndUpdate(at,full);
                var hive=(BeehiveBlockEntity)level.getBlockEntity(at);
                hive.addOccupant(EntityTypes.BEE.create(level,EntitySpawnReason.COMMAND));
                var neighbour=helper.spawn(EntityTypes.BEE,2,3,4);
                neighbour.setHivePos(at.west(2));
                var bear=hungry(level,at,type);
                var goal=raid(bear);
                helper.assertTrue(goal.canUse(),"hungry "+type+" found "+block);
                goal.start();
                advance(goal,OPEN-1);
                helper.assertFalse(bear.honeyed(),"no honey before the final strike");
                helper.assertTrue(hive.isEmpty(),"resident bee released");
                var swarm=level.getEntitiesOfClass(Bee.class,bear.getBoundingBox().inflate(5),bee->at.equals(bee.getHivePos()));
                helper.assertTrue(swarm.size()==1&&swarm.getFirst().getTarget()==bear,"resident defends hive");
                helper.assertTrue(neighbour.getTarget()==null,"other colony unaffected");
                goal.tick();
                helper.assertTrue(bear.honeyed(),"honey on muzzle after final strike");
                helper.assertTrue(level.getBlockEntity(at)==hive&&level.getBlockState(at)==full.setValue(BeehiveBlock.HONEY_LEVEL,0),
                        "only the honey level changes");
                helper.assertItemEntityNotPresent(Items.HONEYCOMB);
                advance(goal,RaidNestGoal.FEED_TICKS);
                helper.assertTrue(bear.doing()==MobBehaviour.Doing.STUNG&&!goal.canContinueToUse(),"full feeding animation");
                goal.stop();
                neighbour.discard();
                swarm.getFirst().discard();
                level.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());
            }
        }
        helper.succeed();
    }

    @GameTest
    public void apiaryProtectionDuringRaids(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(4,3,3));
        var type=BrownBearContent.BLACK_BEAR;
        var full=Blocks.BEEHIVE.defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL,5).setValue(BeehiveBlock.FACING,Direction.SOUTH);
        var rules=level.getGameRules();
        boolean before=rules.get(GameRules.MOB_GRIEFING);
        try {
            rules.set(GameRules.MOB_GRIEFING,true,level.getServer());
            level.setBlockAndUpdate(at,full.setValue(BeehiveBlock.HONEY_LEVEL,4));
            helper.assertFalse(raid(hungry(level,at,type)).canUse(),"unripe honey");
            level.setBlockAndUpdate(at,full);
            var hive=(BeehiveBlockEntity)level.getBlockEntity(at);
            hive.addOccupant(EntityTypes.BEE.create(level,EntitySpawnReason.COMMAND));
            var cub=hungry(level,at,type);
            cub.setBaby(true);
            helper.assertFalse(raid(cub).canUse(),"cub cannot tear hive");
            var stock=hungry(level,at,type);
            stock.addTag(LandStock.TAG);
            helper.assertFalse(raid(stock).canUse(),"stocked bear cannot raid");
            level.setBlockAndUpdate(at.below(),Blocks.CAMPFIRE.defaultBlockState());
            helper.assertFalse(raid(hungry(level,at,type)).canUse(),"smoke protects hive");
            level.setBlockAndUpdate(at.below(),Blocks.AIR.defaultBlockState());

            var raider=hungry(level,at,type);
            var goal=raid(raider);
            helper.assertTrue(goal.canUse(),"ripe hive");
            goal.start();
            raider.tame(helper.makeMockPlayer(GameType.SURVIVAL));
            helper.assertFalse(goal.canContinueToUse(),"taming interrupts a raid");
            goal.stop();

            raider=hungry(level,at,type);
            goal=raid(raider);
            helper.assertTrue(goal.canUse(),"wild bear may still raid");
            goal.start();
            advance(goal,RaidNestGoal.PASS_TICKS-1);
            rules.set(GameRules.MOB_GRIEFING,false,level.getServer());
            goal.tick(); // rule flips between the selector check and the strike
            helper.assertFalse(goal.canContinueToUse()||raid(hungry(level,at,type)).canUse(),"mob griefing off");
            rules.set(GameRules.MOB_GRIEFING,true,level.getServer());
            level.setBlockAndUpdate(at.west(),Blocks.STONE.defaultBlockState());
            goal=raid(hungry(level,at,type));
            if(goal.canUse()) {
                goal.start();
                advance(goal,OPEN);
                goal.stop();
            }
            helper.assertTrue(hive.getOccupantCount()==1&&level.getBlockState(at)==full,"no swarm or theft through walls");
            level.setBlockAndUpdate(at.west(),Blocks.AIR.defaultBlockState());
            raider=hungry(level,at,type);
            goal=raid(raider);
            helper.assertTrue(goal.canUse(),"unblocked hive");
            goal.start();
            advance(goal,OPEN-1);
            level.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(at,full);
            goal.tick();
            helper.assertTrue(!raider.honeyed()&&level.getBlockState(at)==full,"replacement hive is safe");
        } finally {
            rules.set(GameRules.MOB_GRIEFING,before,level.getServer());
            level.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }

    private static BrownBear hungry(ServerLevel level,BlockPos at,EntityType<BrownBear> type) {
        var bear=type.create(level,EntitySpawnReason.COMMAND);
        var tag=new CompoundTag();
        tag.putFloat("Belly",.1F);
        tag.putBoolean("Foraging",true);
        bear.readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),tag));
        bear.snapTo(at.getX()-1.5,at.getY()-1,at.getZ()+.5,0,0);
        return bear;
    }
    private static RaidNestGoal raid(BrownBear bear) {
        for(var wrap:bear.getGoalSelector().getAvailableGoals()) if(wrap.getGoal() instanceof RaidNestGoal raid) return raid;
        throw new AssertionError("missing raid goal on "+bear.getType());
    }
    private static void advance(RaidNestGoal goal,int ticks) {
        for(int i=0;i<ticks;i++) {
            if(!goal.canContinueToUse()) throw new AssertionError("raid ended after "+i+" of "+ticks+" ticks");
            goal.tick();
        }
    }
}
