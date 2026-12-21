package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.mob.MobBehaviour;
import org.realisticworldgen.fabric.mob.RaidNestGoal;
import org.realisticworldgen.fabric.mob.RubTreeGoal;

import java.util.List;

/** Exercise actual server movement beside a trunk, including the transition back to solid ground. */
public class BearClimbingGameTests {
    private static final List<EntityType<BrownBear>> SPECIES=List.of(BrownBearContent.BROWN_BEAR,BrownBearContent.BLACK_BEAR);

    private static BlockPos tree(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,2,3));
        for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++)
            level.setBlockAndUpdate(at.offset(x,-1,z),Blocks.GRASS_BLOCK.defaultBlockState());
        for(int i=0;i<=5;i++) level.setBlockAndUpdate(at.north().above(i),Blocks.OAK_LOG.defaultBlockState());
        return at;
    }

    private static BrownBear bear(GameTestHelper helper,BlockPos at,EntityType<BrownBear> type) {
        var bear=type.create(helper.getLevel(),EntitySpawnReason.COMMAND);
        bear.snapTo(Vec3.atBottomCenterOf(at));
        bear.setOnGround(true);
        return bear;
    }

    private static BrownBear hungry(GameTestHelper helper,BlockPos at,EntityType<BrownBear> type) {
        var bear=bear(helper,at,type);
        var tag=new CompoundTag();
        tag.putFloat("Belly",.1F);
        tag.putBoolean("Foraging",true);
        bear.readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING,helper.getLevel().registryAccess(),tag));
        return bear;
    }

    @GameTest
    public void savedLeadProtectsTheColonyBeforeAndDuringAClimb(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=tree(helper);
        var pos=at.above(5);
        var keeper=helper.makeMockPlayer(GameType.SURVIVAL);
        keeper.snapTo(Vec3.atBottomCenterOf(at.east()));
        var saved=TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);
        saved.child("leash").store("UUID",net.minecraft.core.UUIDUtil.CODEC,keeper.getUUID());
        var tag=saved.buildResult();
        var full=Blocks.BEE_NEST.defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL,5);
        level.setBlockAndUpdate(pos,full);
        for(var type:SPECIES) for(boolean pet:new boolean[]{false,true}) {
            var animal=bear(helper,at,type);
            if(pet) animal.tame(keeper);
            var raid=animal.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                    .filter(RaidNestGoal.class::isInstance).findFirst().orElseThrow();
            animal.readLeashData(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),tag));
            helper.assertTrue(animal.mayBeLeashed()&&!animal.isLeashed(),"waiting for holder");
            helper.assertFalse(raid.canUse(),"a saved lead prevents searching");
            animal.setLeashData(null);
            animal.tickCount+=RaidNestGoal.LOOK_EVERY;
            helper.assertTrue(raid.canUse(),"unrestrained bear can find the same colony");
            raid.start();
            raid.tick();
            helper.assertTrue(animal.isTreeClimbing(),"climb started");
            animal.setDeltaMovement(Vec3.ZERO);
            animal.readLeashData(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),tag));
            var pending=animal.getLeashData();
            raid.tick();
            helper.assertFalse(raid.canContinueToUse()||animal.isTreeClimbing()||animal.honeyed(),"released trunk");
            helper.assertTrue(pending!=null&&animal.getLeashData()==pending&&animal.getDeltaMovement().equals(Vec3.ZERO)
                    &&level.getBlockState(pos)==full,"lead preserved and hive left alone");
            raid.stop();
        }
        level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
        helper.succeed();
    }

    @GameTest
    public void leadAfterHarvestReleasesTheTrunkAndKeepsTheHoney(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=tree(helper);
        var pos=at.above(5);
        var keeper=helper.makeMockPlayer(GameType.SURVIVAL);
        keeper.snapTo(Vec3.atBottomCenterOf(at.east()));
        var full=Blocks.BEEHIVE.defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL,5);
        for(var type:SPECIES) {
            level.setBlockAndUpdate(pos,full);
            var animal=hungry(helper,at,type);
            for(int tick=1;tick<=320&&!animal.honeyed();tick++) {
                animal.tickCount=tick;
                animal.aiStep();
            }
            helper.assertTrue(animal.honeyed()&&animal.isTreeClimbing(),"harvested above ground");
            animal.setLeashedTo(keeper,false);
            animal.setDeltaMovement(Vec3.ZERO);
            animal.getGoalSelector().tickRunningGoals(false);
            helper.assertTrue(animal.getLeashHolder()==keeper&&!animal.isTreeClimbing()
                    &&animal.getDeltaMovement().equals(Vec3.ZERO),"lead now controls movement");
            helper.assertTrue(animal.honeyed()&&animal.hasHoneyPaws()
                    &&level.getBlockState(pos)==full.setValue(BeehiveBlock.HONEY_LEVEL,0),"one harvest");
            level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }

    @GameTest
    public void replacingAColonyStopsTheNextClimbTick(GameTestHelper helper) {
        var at=tree(helper);
        var level=helper.getLevel();
        var pos=at.above(4);
        var ripe=Blocks.BEE_NEST.defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL,5)
                .setValue(BeehiveBlock.FACING,Direction.SOUTH);
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(Vec3.atBottomCenterOf(at.east()));
        for(var type:SPECIES) for(boolean pet:new boolean[]{false,true}) {
            level.setBlockAndUpdate(pos,ripe);
            var animal=bear(helper,at,type);
            if(pet) animal.tame(owner);
            var selector=animal.getGoalSelector();
            var raid=selector.getAvailableGoals().stream().filter(g->g.getGoal() instanceof RaidNestGoal)
                    .findFirst().orElseThrow();
            helper.assertTrue(raid.canUse(),"selected full nest");
            raid.start();
            try {
                selector.tickRunningGoals(false);
                helper.assertTrue(animal.isTreeClimbing()&&animal.getDeltaMovement().y>0,"started climbing");
                animal.setDeltaMovement(Vec3.ZERO);
                level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
                level.setBlockAndUpdate(pos,ripe);
                selector.tickRunningGoals(false);
                helper.assertFalse(animal.isTreeClimbing()||animal.getDeltaMovement().y>0||animal.honeyed(),
                        "stopped before climbing toward the replacement colony");
                helper.assertTrue(level.getBlockState(pos)==ripe,"replacement nest untouched");
            } finally {
                raid.stop();
                level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
            }
        }
        helper.succeed();
    }

    @GameTest
    public void shortTrunkExposesTheHiveFaceUntilTheSupportChanges(GameTestHelper helper) {
        var at=tree(helper);
        var level=helper.getLevel();
        var post=at.north();
        var nest=post.above(2);
        var log=Blocks.OAK_LOG.defaultBlockState();
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(Vec3.atBottomCenterOf(at.east()));
        for(var type:SPECIES) for(boolean pet:new boolean[]{false,true}) for(var block:List.of(Blocks.BEE_NEST,Blocks.BEEHIVE)) {
            var full=block.defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL,5)
                    .setValue(BeehiveBlock.FACING,Direction.SOUTH);
            level.setBlockAndUpdate(nest,full);
            var animal=bear(helper,at,type);
            if(pet) animal.tame(owner);
            var raid=animal.getGoalSelector().getAvailableGoals().stream().map(w->w.getGoal())
                    .filter(RaidNestGoal.class::isInstance).map(RaidNestGoal.class::cast).findFirst().orElseThrow();
            helper.assertTrue(raid.canUse(),"ripe colony on two upright logs");
            raid.start();
            try {
                for(int i=1;i<RaidNestGoal.PASSES*RaidNestGoal.PASS_TICKS;i++) raid.tick();
                helper.assertTrue(animal.phase()>.8F&&!animal.isTreeClimbing()&&animal.getNavigation().isDone()
                        &&!animal.honeyed(),"working the near face from the ground");
                level.setBlockAndUpdate(post,log.setValue(BlockStateProperties.AXIS,Direction.Axis.X));
                raid.tick();
                helper.assertTrue(!animal.honeyed()&&level.getBlockState(nest)==full,"lost support before last strike");
                level.setBlockAndUpdate(post,log);
                raid.tick();
                helper.assertTrue(animal.honeyed()&&animal.hasHoneyPaws()&&animal.isEatingComb()&&animal.onGround()
                        &&level.getBlockState(nest)==full.setValue(BeehiveBlock.HONEY_LEVEL,0)
                        &&level.getBlockState(nest.below())==log,"landed strike leaves hive and trunk intact");
            } finally {
                raid.stop();
                level.setBlockAndUpdate(post,log);
                level.setBlockAndUpdate(nest,Blocks.AIR.defaultBlockState());
            }
        }
        helper.succeed();
    }

    @GameTest
    public void climbBesideNestOnTopOfUprightLogs(GameTestHelper helper) {
        var at=tree(helper);
        var level=helper.getLevel();
        var nest=at.north().above(5);
        var ripe=Blocks.BEE_NEST.defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL,5)
                .setValue(BeehiveBlock.FACING,Direction.SOUTH);
        for(var type:SPECIES) {
            level.setBlockAndUpdate(nest,ripe);
            var animal=hungry(helper,at,type);
            boolean climbed=false;
            for(int tick=1;tick<=400&&!animal.isEatingComb();tick++) {
                animal.tickCount=tick;
                animal.aiStep();
                climbed|=animal.isTreeClimbing();
            }
            helper.assertTrue(climbed&&animal.hasHoneyPaws()&&animal.isEatingComb()&&animal.onGround(),
                    "reached exposed nest face above solid logs and landed "+type+" "+animal.position());
            helper.assertTrue(level.getBlockState(nest)==ripe.setValue(BeehiveBlock.HONEY_LEVEL,0)
                    &&level.getBlockState(nest.below()).is(Blocks.OAK_LOG),"harvest preserves supporting log");
        }
        helper.succeed();
    }

    @GameTest
    public void lowBranchInterruptsAStandingBearBeforeTheNextStrike(GameTestHelper helper) {
        var at=tree(helper);
        var level=helper.getLevel();
        for(var type:SPECIES) {
            var animal=bear(helper,at,type);
            animal.keep(at.north());
            var goal=new RubTreeGoal(animal,animal,animal,.85,()->true,0);
            helper.assertTrue(goal.canUse(),"three blocks of headroom");
            goal.start();
            goal.tick();
            helper.assertTrue(goal.atTheTree(),"settled against the trunk");
            level.setBlockAndUpdate(at.above(2),Blocks.OAK_LOG.defaultBlockState());
            goal.tick();
            helper.assertFalse(goal.atTheTree(),"third cell occupied");
            helper.assertTrue(animal.doing()==MobBehaviour.Doing.IDLE,"working pose released");
            helper.assertTrue(level.getBlockState(at.above(2)).is(Blocks.OAK_LOG),"branch untouched");
            level.setBlockAndUpdate(at.above(2),Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }

    @GameTest
    public void displacedBearStopsScratching(GameTestHelper helper) {
        var at=tree(helper);
        for(var type:SPECIES) {
            var animal=bear(helper,at,type);
            animal.keep(at.north());
            var goal=new RubTreeGoal(animal,animal,animal,.85,()->true,0);
            helper.assertTrue(goal.canUse(),"approach open ground");
            goal.start();
            goal.tick();
            helper.assertTrue(goal.atTheTree(),"started on the ground");
            animal.snapTo(Vec3.atBottomCenterOf(at.above(3)));
            animal.setOnGround(false);
            goal.tick();
            helper.assertFalse(goal.canContinueToUse()||goal.atTheTree(),"airborne bear released the trunk");
            goal.stop();
        }
        helper.succeed();
    }

    @GameTest
    public void aBearCanReachHoneyThroughUndergrowthWithoutClearingIt(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=tree(helper);
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(Vec3.atBottomCenterOf(at.east()));
        for(int x=-1;x<=1;x++) for(int z=2;z<=4;z++)
            level.setBlockAndUpdate(at.offset(x,-1,z),Blocks.GRASS_BLOCK.defaultBlockState());
        for(var type:SPECIES) for(boolean pet:new boolean[]{false,true}) for(int height:new int[]{3,5}) {
            var animal=bear(helper,at.south(4),type);
            if(pet) animal.tame(owner);
            var plant=animal.blackBear()?(pet?Blocks.LARGE_FERN:Blocks.FERN):(pet?Blocks.TALL_GRASS:Blocks.SHORT_GRASS);
            if(plant instanceof DoublePlantBlock) DoublePlantBlock.placeAt(level,plant.defaultBlockState(),at,Block.UPDATE_ALL);
            else level.setBlockAndUpdate(at,plant.defaultBlockState());
            var hive=at.above(height);
            var full=(pet?Blocks.BEEHIVE:Blocks.BEE_NEST).defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL,5);
            level.setBlockAndUpdate(hive,full);
            int climbs=0;
            for(int tick=1;tick<=360&&!animal.isEatingComb();tick++) {
                boolean before=animal.isTreeClimbing();
                animal.tickCount=tick;
                animal.aiStep();
                if(!before&&animal.isTreeClimbing()) climbs++;
            }
            helper.assertTrue(climbs==(height==5?1:0)&&animal.isEatingComb()&&animal.onGround()
                    &&animal.honeyed()&&animal.hasHoneyPaws()&&animal.getHealth()==animal.getMaxHealth(),
                    "climb only for high honey and land to eat "+plant+" "+height);
            helper.assertTrue(level.getBlockState(hive)==full.setValue(BeehiveBlock.HONEY_LEVEL,0)
                    &&level.getBlockState(at).is(plant)&&(!(plant instanceof DoublePlantBlock)||level.getBlockState(at.above()).is(plant))
                    &&level.getBlockState(at.north()).is(Blocks.OAK_LOG),"one harvest leaves the tree and plants intact");
            level.setBlockAndUpdate(hive,Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }

    @GameTest
    public void climbToHiveThenEatOnGround(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=tree(helper);
        var hive=at.above(5);
        for(var type:SPECIES) for(var block:List.of(Blocks.BEE_NEST,Blocks.BEEHIVE)) {
            var full=block.defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL,5);
            level.setBlockAndUpdate(hive,full);
            var bear=hungry(helper,at,type);
            boolean reached=false;
            for(int tick=1;tick<=320&&bear.doing()!=MobBehaviour.Doing.STUNG;tick++) {
                bear.tickCount=tick;
                bear.aiStep();
                reached|=bear.isTreeClimbing()&&bear.getY()>at.getY()+2;
            }
            helper.assertTrue(reached&&bear.honeyed()&&bear.hasHoneyPaws(),"climbed to collect honey");
            helper.assertTrue(!bear.isTreeClimbing()&&bear.onGround()&&bear.isEatingComb()
                    &&bear.getHealth()==bear.getMaxHealth(),"safe descent to eat on the ground");
            helper.assertTrue(level.getBlockState(hive)==full.setValue(BeehiveBlock.HONEY_LEVEL,0),"hive preserved");
            level.setBlockAndUpdate(hive,Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }

    @GameTest
    public void recoverFromKnockbackAtHighNest(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=tree(helper);
        var hive=at.above(5);
        for(int x=-1;x<=1;x++) for(int z=2;z<=3;z++)
            level.setBlockAndUpdate(at.offset(x,-1,z),Blocks.GRASS_BLOCK.defaultBlockState());
        for(var type:SPECIES) {
            var full=Blocks.BEE_NEST.defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL,5);
            level.setBlockAndUpdate(hive,full);
            var bear=hungry(helper,at.south(2),type);
            boolean pushed=false,released=false,reclimbed=false;
            int limit=RaidNestGoal.WALK_LIMIT+RaidNestGoal.PASSES*RaidNestGoal.PASS_TICKS+40;
            for(int tick=1;tick<=limit&&!bear.isEatingComb();tick++) {
                bear.tickCount=tick;
                bear.aiStep();
                if(!pushed&&bear.isTreeClimbing()&&bear.getY()>at.getY()+2&&bear.phase()>.7F) {
                    bear.move(MoverType.SELF,new Vec3(.45,0,0));
                    pushed=true;
                } else if(pushed&&!bear.isTreeClimbing()) released=true;
                else if(released&&bear.isTreeClimbing()) reclimbed=true;
            }
            helper.assertTrue(pushed&&released,"approach from two blocks away and lose grip");
            helper.assertTrue(reclimbed&&bear.isEatingComb()&&bear.onGround()&&bear.hasHoneyPaws()
                    &&bear.getHealth()==bear.getMaxHealth(),
                    "reacquire the trunk and finish the raid within the original walk limit");
            helper.assertTrue(level.getBlockState(hive)==full.setValue(BeehiveBlock.HONEY_LEVEL,0),"one successful harvest");
            level.setBlockAndUpdate(hive,Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }

    @GameTest
    public void tamingOnTrunkCancelsRaidAndDelaysCombUntilLanding(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=tree(helper);
        var hive=at.above(5);
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(Vec3.atBottomCenterOf(at.east()));
        for(var type:SPECIES) {
            var full=Blocks.BEEHIVE.defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL,5);
            level.setBlockAndUpdate(hive,full);
            var bear=hungry(helper,at,type);
            for(int tick=1;tick<=60&&bear.getY()<at.getY()+2;tick++) {
                bear.tickCount=tick;
                bear.aiStep();
            }
            helper.assertTrue(bear.isTreeClimbing()&&!bear.onGround(),"mid-climb");
            owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.HONEYCOMB));
            helper.assertTrue(bear.interact(owner,InteractionHand.MAIN_HAND,Vec3.ZERO).consumesAction()
                    &&bear.isOwnedBy(owner)&&!bear.isTreeClimbing()&&!bear.isEatingComb(),"tame without floating pose");
            for(int i=0;i<30;i++) {bear.tickCount++;bear.aiStep();}
            helper.assertTrue(bear.isEatingComb()&&bear.onGround()&&bear.getHealth()==bear.getMaxHealth(),"land and eat");
            helper.assertTrue(level.getBlockState(hive)==full&&bear.getGoalSelector().getAvailableGoals().stream()
                    .noneMatch(g->g.isRunning()&&g.getGoal() instanceof RaidNestGoal),"pet abandons its wild raid");
            level.setBlockAndUpdate(hive,Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }

    @GameTest
    public void petsNeverClimbAtRandom(GameTestHelper helper) {
        var at=tree(helper);
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        for(var type:SPECIES) for(boolean cub:new boolean[]{false,true}) {
            var bear=bear(helper,at,type);
            bear.setBaby(cub);
            owner.snapTo(bear.position().add(1,0,0));
            bear.tame(owner);
            var climb=bear.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                    .filter(BearClimbing.class::isInstance).map(BearClimbing.class::cast).findFirst().orElseThrow();
            bear.tickCount=300;
            bear.setOrderedToSit(true);
            helper.assertFalse(climb.canUse(),"stay prevents climbing");
            bear.setOrderedToSit(false);
            owner.snapTo(bear.position().add(8,0,0));
            helper.assertFalse(climb.canUse(),"follow takes priority");
            owner.snapTo(bear.position().add(1,0,0));
            boolean climbed=false;
            for(int i=0;i<110;i++) {
                bear.tickCount++;
                bear.aiStep();
                climbed|=bear.isTreeClimbing()&&bear.getY()>at.getY()+1.8;
            }
            helper.assertFalse(climbed||bear.isTreeClimbing(),"no idle climbing");
        }
        helper.succeed();
    }

    @GameTest
    public void noClimbingWallsOrMissingLogs(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=tree(helper);
        var bear=bear(helper,at,BrownBearContent.BLACK_BEAR);
        var climb=new BearClimbing(bear);
        helper.assertFalse(climb.canUse(),"wild bears do not climb at random");
        var player=helper.makeMockPlayer(GameType.SURVIVAL);
        player.snapTo(bear.position().add(2,0,0));
        bear.hurtServer(level,player.damageSources().playerAttack(player),1);
        helper.assertTrue(bear.retreating(),"black bear flees");
        var log=at.north().above();
        for(var block:List.of(Blocks.STONE.defaultBlockState(),Blocks.OAK_LOG.defaultBlockState()
                .setValue(BlockStateProperties.AXIS,Direction.Axis.X))) {
            level.setBlockAndUpdate(log,block);
            bear.tickCount+=1000;
            helper.assertFalse(climb.canUse(),"requires continuous upright logs");
        }
        level.setBlockAndUpdate(log,Blocks.OAK_LOG.defaultBlockState());
        bear.tickCount+=1000;
        helper.assertTrue(climb.canUse(),"escape up the tree");
        climb.start();
        climb.tick();
        helper.assertTrue(bear.isTreeClimbing(),"latched");
        level.setBlockAndUpdate(log,Blocks.AIR.defaultBlockState());
        climb.tick();
        helper.assertFalse(bear.isTreeClimbing()||climb.canContinueToUse(),"loss of support releases grip");
        helper.succeed();
    }

    @GameTest
    public void fullBearsSeekHoneyAndComeDown(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=tree(helper);
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(Vec3.atBottomCenterOf(at.east()));
        for(int x=-1;x<=1;x++) for(int z=2;z<=4;z++)
            level.setBlockAndUpdate(at.offset(x,-1,z),Blocks.GRASS_BLOCK.defaultBlockState());
        for(var type:SPECIES) for(boolean pet:new boolean[]{true,false}) for(int height:new int[]{1,5}) {
            var pos=at.above(height);
            var full=(height==1?Blocks.BEEHIVE:Blocks.BEE_NEST).defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL,5);
            level.setBlockAndUpdate(pos,full);
            var bear=bear(helper,at.south(4),type);
            var data=new CompoundTag();
            data.putFloat("Belly",1F);
            bear.readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data));
            if(pet) bear.tame(owner);
            boolean climbed=false;
            for(int tick=1;tick<=380&&!bear.isEatingComb();tick++) {
                bear.tickCount=tick;
                bear.aiStep();
                climbed|=bear.isTreeClimbing();
            }
            helper.assertTrue(bear.isEatingComb()&&bear.hasHoneyPaws()&&bear.honeyed()&&bear.onGround()
                    &&climbed==(height==5),"full "+type+" pet="+pet+" height="+height+" at "+bear.position()+" doing "+bear.doing());
            helper.assertTrue(level.getBlockState(pos)==full.setValue(BeehiveBlock.HONEY_LEVEL,0),"harvest leaves colony");
            level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }

    @GameTest
    public void keeperCanReserveHoneyWithoutOrderingStay(GameTestHelper helper) {
        var at=tree(helper);
        var level=helper.getLevel();
        var pos=at.above(2);
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        var guest=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(Vec3.atBottomCenterOf(at.south().east()));
        guest.snapTo(owner.position());
        guest.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.GLASS_BOTTLE));
        owner.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.GLASS_BOTTLE,3));
        for(var type:SPECIES) for(var block:List.of(Blocks.BEE_NEST,Blocks.BEEHIVE)) {
            var full=block.defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL,5);
            level.setBlockAndUpdate(pos,full);
            var pet=bear(helper,at.south(),type);
            pet.tame(owner);
            var raid=pet.getGoalSelector().getAvailableGoals().stream()
                    .filter(w->w.getGoal() instanceof RaidNestGoal).findFirst().orElseThrow();
            helper.assertTrue(raid.canUse(),"ripe colony in reach");
            raid.start();
            helper.assertFalse(guest.interactOn(pet,InteractionHand.MAIN_HAND,Vec3.ZERO).consumesAction(),"guest cannot give orders");
            helper.assertTrue(raid.canContinueToUse(),"guest has no effect");
            helper.assertFalse(owner.interactOn(pet,InteractionHand.MAIN_HAND,Vec3.ZERO).consumesAction(),"yield to offhand");
            helper.assertTrue(owner.interactOn(pet,InteractionHand.OFF_HAND,Vec3.ZERO).consumesAction(),"owner reserves honey");
            raid.tick(); // A running goal may tick before the selector checks it again.
            helper.assertFalse(raid.canContinueToUse()||pet.isTreeClimbing()||pet.isOrderedToSit()||pet.isVehicle(),"raid alone stops");
            raid.stop();
            pet.tickCount+=RaidNestGoal.LOOK_EVERY;
            helper.assertTrue(!raid.canUse()&&level.getBlockState(pos)==full&&owner.getOffhandItem().getCount()==3,
                    "next search blocked, full colony and bottles intact");
            level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }

    @GameTest
    public void petRaidRespectsCommandsAndSmoke(GameTestHelper helper) {
        var at=tree(helper);
        var level=helper.getLevel();
        var pos=at.above(2);
        var full=Blocks.BEEHIVE.defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL,5);
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        var pet=bear(helper,at.south(),BrownBearContent.BLACK_BEAR);
        owner.snapTo(pet.position().add(1,0,0));
        pet.tame(owner);
        var raid=pet.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                .filter(RaidNestGoal.class::isInstance).findFirst().orElseThrow();
        level.setBlockAndUpdate(pos,full);
        pet.setOrderedToSit(true);
        helper.assertFalse(raid.canUse(),"stay");
        pet.setOrderedToSit(false);
        owner.snapTo(pet.position().add(12,0,0));
        helper.assertFalse(raid.canUse(),"distant owner");
        owner.snapTo(pet.position().add(1,0,0));
        level.setBlockAndUpdate(at,Blocks.CAMPFIRE.defaultBlockState());
        helper.assertFalse(raid.canUse(),"smoke");
        level.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());
        pet.tickCount+=RaidNestGoal.LOOK_EVERY;
        helper.assertTrue(raid.canUse(),"unprotected hive");
        raid.start();
        for(int t=0;t<RaidNestGoal.PASS_TICKS/2+1;t++)raid.tick();
        helper.assertFalse(pet.reared(),"paws stay down through the first half of the pass");
        raid.tick();
        helper.assertTrue(pet.reared()&&!pet.isTreeClimbing(),"companion rises to reach a low hive");
        pet.setOrderedToSit(true);
        helper.assertFalse(pet.reared(),"stay cancels the reach immediately");
        helper.assertFalse(raid.canContinueToUse(),"stay interrupts raid");
        raid.stop();
        helper.assertTrue(level.getBlockState(pos)==full,"hive intact");
        level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
        helper.succeed();
    }

    @GameTest
    public void scratchingStopsWhenOwnerLeaves(GameTestHelper helper) {
        var at=tree(helper);
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        for(var type:SPECIES) {
            var animal=bear(helper,at,type);
            owner.snapTo(animal.position().add(1,0,0));
            animal.tame(owner);
            animal.keep(at.north());
            var goal=animal.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                    .filter(RubTreeGoal.class::isInstance).map(RubTreeGoal.class::cast).findFirst().orElseThrow();
            boolean ready=false;
            for(int i=0;i<150&&!ready;i++) {
                animal.tickCount+=100;
                ready=goal.canUse();
            }
            helper.assertTrue(ready,"companion chooses tree with owner nearby");
            goal.start();
            goal.tick();
            helper.assertTrue(goal.atTheTree(),"scratching started");
            owner.snapTo(animal.position().add(12,0,0));
            helper.assertFalse(goal.canContinueToUse(),"owner left the tree");
            goal.tick();
            helper.assertFalse(goal.atTheTree(),"no late scratch after owner leaves");
            goal.stop();
        }
        helper.succeed();
    }

    @GameTest
    public void sidewaysLogsAreNotAScratchingTree(GameTestHelper helper) {
        var at=tree(helper);
        var trunk=at.north();
        var animal=bear(helper,at,BrownBearContent.BLACK_BEAR);
        animal.keep(trunk);
        var goal=new RubTreeGoal(animal,animal,animal,.85,()->true,0);
        helper.assertTrue(goal.canUse(),"upright trunk available");
        goal.start();
        goal.tick();
        var beam=Blocks.OAK_LOG.defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.X);
        for(int i=0;i<=5;i++) helper.getLevel().setBlockAndUpdate(trunk.above(i),beam);
        helper.assertFalse(goal.canContinueToUse(),"horizontal beams replaced the trunk");
        goal.stop();
        helper.assertFalse(goal.canUse(),"stack of beams is not a standing tree");
        helper.succeed();
    }

    @GameTest
    public void scratchingKeepsBarkAndAir(GameTestHelper helper) {
        var at=tree(helper);
        var level=helper.getLevel();
        var trunk=at.north();
        for(var type:SPECIES) {
            var animal=bear(helper,at,type);
            animal.keep(trunk);
            var goal=new RubTreeGoal(animal,animal,animal,.85,()->true,0);
            int[] hits={0};
            goal.onRake(i->hits[0]++);
            for(int trial=0;trial<50&&hits[0]==0;trial++) {
                helper.assertTrue(goal.canUse(),"trunk reachable");
                goal.start();
                for(int i=0;i<210&&goal.canContinueToUse();i++) goal.tick();
                goal.stop();
            }
            helper.assertTrue(hits[0]==5,"all five strikes");
            for(int h=0;h<=5;h++) helper.assertTrue(level.getBlockState(trunk.above(h)).is(Blocks.OAK_LOG)
                    &&level.getBlockState(at.above(h)).isAir(),"unchanged trunk and empty space at "+h);
        }
        helper.succeed();
    }

    @GameTest
    public void climbToPursueOnlyAnExistingElevatedTarget(GameTestHelper helper) {
        var at=tree(helper);
        var level=helper.getLevel();
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(Vec3.atBottomCenterOf(at.east()));
        for(var type:SPECIES) {
            var bear=bear(helper,at,type);
            bear.tame(owner);
            var climb=bear.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                    .filter(BearClimbing.class::isInstance).map(BearClimbing.class::cast).findFirst().orElseThrow();
            var zombie=net.minecraft.world.entity.EntityTypes.ZOMBIE.create(level,EntitySpawnReason.COMMAND);
            zombie.snapTo(bear.position().add(.4,0,0));
            bear.setTarget(zombie);
            helper.assertFalse(climb.canUse(),"ground target stays a normal chase");
            zombie.snapTo(bear.position().add(5,3,0));
            helper.assertFalse(climb.canUse(),"unrelated trunk ignored");
            bear.tickCount+=30;
            zombie.snapTo(bear.position().add(.3,3,0));
            boolean reached=false;
            for(int i=0;i<60&&zombie.getHealth()==zombie.getMaxHealth();i++) {
                bear.tickCount++;
                bear.aiStep();
                reached|=bear.isTreeClimbing()&&bear.getY()>at.getY()+1;
            }
            helper.assertTrue(reached&&zombie.getHealth()<zombie.getMaxHealth(),"climb to reach opponent");
        }
        helper.succeed();
    }
}
