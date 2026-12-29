package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.AgeLockChecks;
import org.realisticworldgen.fabric.GliderContent;
import org.realisticworldgen.fabric.HermitCrab;
import org.realisticworldgen.fabric.Heron;
import org.realisticworldgen.fabric.HeronContent;
import org.realisticworldgen.fabric.Penguin;
import org.realisticworldgen.fabric.PenguinContent;
import org.realisticworldgen.fabric.SeaOtterContent;
import org.realisticworldgen.fabric.SeaShellsBlock;
import org.realisticworldgen.fabric.ShoreLife;
import org.realisticworldgen.fabric.SugarGlider;
import org.realisticworldgen.fabric.bird.BirdBurrowBlock;
import org.realisticworldgen.fabric.bird.BirdContent;
import org.realisticworldgen.fabric.bird.BirdEggs;
import org.realisticworldgen.fabric.bird.BirdNestBlock;
import org.realisticworldgen.fabric.bird.DefendNestGoal;
import org.realisticworldgen.fabric.bird.EggClock;
import org.realisticworldgen.fabric.bird.NestClaims;
import org.realisticworldgen.fabric.bird.Nests;
import org.realisticworldgen.fabric.bird.NestingGoal;
import org.realisticworldgen.fabric.mob.ColonyDenGoal;
import org.realisticworldgen.fabric.mob.RideParentGoal;
import org.realisticworldgen.fabric.mob.RideShoulderGoal;
import org.realisticworldgen.fabric.mob.ScavengeChecks;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.TreeSet;

public class WildlifeBreedingGameTests {
    @GameTest
    public void ownerLocksYoungCompanionsWithOneOffhandFlower(GameTestHelper helper) {AgeLockChecks.companions(helper,false);}
    @GameTest
    public void onlyTheOwnerCanUnlockYoungCompanions(GameTestHelper helper) {AgeLockChecks.companions(helper,true);}
    @GameTest
    public void penguinsKeepMealsUntilChicksCanGrow(GameTestHelper helper) {AgeLockChecks.penguins(helper);}

    @GameTest
    public void hyenasShareOnlyThreePortions(GameTestHelper helper) {PredatorChecks.hyenas(helper,"share");}
    @GameTest
    public void hyenaStopsEatingWhenLeashed(GameTestHelper helper) {PredatorChecks.hyenas(helper,"leash");}
    @GameTest
    public void hyenaKeepsItsCooldownAfterReload(GameTestHelper helper) {PredatorChecks.hyenas(helper,"reload");}
    @GameTest
    public void hyenaCanFinishASingleMeal(GameTestHelper helper) {PredatorChecks.hyenas(helper,"eat");}

    @GameTest
    public void sableSparesKeptPrey(GameTestHelper helper) {PredatorChecks.sable(helper,"kept");}
    @GameTest
    public void sableSparesNewlyNamedPrey(GameTestHelper helper) {PredatorChecks.sable(helper,"name");}
    @GameTest
    public void sableSparesNewlyLeashedPrey(GameTestHelper helper) {PredatorChecks.sable(helper,"leash");}
    @GameTest
    public void sableBitesWildPrey(GameTestHelper helper) {PredatorChecks.sable(helper,"wild");}
    @GameTest
    public void lynxLeavesPlayerStackAtKill(GameTestHelper helper) {PredatorChecks.lynx(helper,false);}
    @GameTest
    public void lynxLeavesPlayerStackDuringMeal(GameTestHelper helper) {PredatorChecks.lynx(helper,true);}

    @GameTest
    public void raccoonSparesReplacementEquipment(GameTestHelper helper) {AnimalCarryChecks.raccoonMeal(helper,"swap");}
    @GameTest
    public void raccoonCannotEatMissingFood(GameTestHelper helper) {AnimalCarryChecks.raccoonMeal(helper,"gone");}
    @GameTest
    public void raccoonRespectsANameOnFood(GameTestHelper helper) {AnimalCarryChecks.raccoonMeal(helper,"name");}
    @GameTest
    public void raccoonKeepsUneatenPortions(GameTestHelper helper) {AnimalCarryChecks.raccoonMeal(helper,"stack");}
    @GameTest
    public void raccoonEatsAnApple(GameTestHelper helper) {AnimalCarryChecks.raccoonMeal(helper,"eat");}
    @GameTest
    public void raccoonStopsWashingAfterWaterIsRemoved(GameTestHelper helper) {AnimalCarryChecks.drainedBank(helper);}
    @GameTest
    public void wolverineProtectsReplacementMeal(GameTestHelper helper) {AnimalCarryChecks.wolverineMeal(helper,"swap");}
    @GameTest
    public void wolverineAbandonsMealForThreat(GameTestHelper helper) {AnimalCarryChecks.wolverineMeal(helper,"threat");}
    @GameTest
    public void wolverineResumesMealAfterReload(GameTestHelper helper) {AnimalCarryChecks.wolverineMeal(helper,"eat");}

    @GameTest
    public void wolvesEatOnlyThePieceTheyTook(GameTestHelper helper) {ScavengeChecks.meal(helper,"occupied");}
    @GameTest
    public void removedMouthfulCannotFeedAWolf(GameTestHelper helper) {ScavengeChecks.meal(helper,"removed");}
    @GameTest
    public void replacementMeatSurvivesInterruptedChewing(GameTestHelper helper) {ScavengeChecks.meal(helper,"replacement");}
    @GameTest
    public void deadWolfCannotFinishEating(GameTestHelper helper) {ScavengeChecks.meal(helper,"dead");}
    @GameTest
    public void tamedWolfLeavesMeatOnTheGround(GameTestHelper helper) {ScavengeChecks.meal(helper,"tamed");}
    @GameTest
    public void wolfCannotEatAPlayersPickup(GameTestHelper helper) {ScavengeChecks.meal(helper,"pickup");}
    @GameTest
    public void wildWolfCanStillEat(GameTestHelper helper) {ScavengeChecks.meal(helper,"ordinary");}

    @GameTest
    public void wolvesStopForNamedPrey(GameTestHelper helper) {AnimalCarryChecks.packHunt(helper,"named");}
    @GameTest
    public void wolvesStopForLeashedPrey(GameTestHelper helper) {AnimalCarryChecks.packHunt(helper,"leashed");}
    @GameTest
    public void wolvesLoseDistantPrey(GameTestHelper helper) {AnimalCarryChecks.packHunt(helper,"distant");}
    @GameTest
    public void wolvesCatchWildPrey(GameTestHelper helper) {AnimalCarryChecks.packHunt(helper,"wild");}
    @GameTest
    public void newlyTamedWolfLeavesPackHunt(GameTestHelper helper) {AnimalCarryChecks.packHunt(helper,"tamed");}
    @GameTest
    public void wolvesReleaseProtectedMeleeTargets(GameTestHelper helper) {AnimalCarryChecks.packHunt(helper,"handoff");}
    @GameTest
    public void wolfHuntLeavesAnotherTargetAlone(GameTestHelper helper) {AnimalCarryChecks.packHunt(helper,"replacement");}

    @GameTest
    public void vultureLosesItsStoneDuringFlight(GameTestHelper helper) {
        AnimalCarryChecks.withStone(helper,AnimalCarryChecks::missingStone);
    }
    @GameTest
    public void vultureKeepsReplacementItems(GameTestHelper helper) {
        AnimalCarryChecks.withStone(helper,AnimalCarryChecks::replacedBone);
    }
    @GameTest
    public void vultureDropsOnlyOneRealBone(GameTestHelper helper) {
        AnimalCarryChecks.withStone(helper,AnimalCarryChecks::droppedBone);
    }

    @GameTest
    public void kingfisherChickIgnoresIncubatingHedgeCup(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,3,3));
        var below=level.getBlockState(at.below());
        var old=level.getBlockState(at);
        var cup=BirdNestBlock.laid(BirdContent.BIRD_NEST.defaultBlockState(),BirdEggs.Species.ROBIN)
                .setValue(BirdNestBlock.HATCH,EggClock.CRACKED);
        var chick=FaunaTwoContent.KINGFISHER.create(level,EntitySpawnReason.BREEDING);
        try {
            level.setBlockAndUpdate(at.below(),Blocks.OAK_LEAVES.defaultBlockState().setValue(BlockStateProperties.PERSISTENT,true));
            level.setBlockAndUpdate(at,cup);
            chick.setAge(EggClock.CHICK_AGE);
            chick.snapTo(Vec3.atCenterOf(at));
            chick.getGoalSelector().tick();
            helper.assertTrue(chick.pinPoint()==null&&level.getBlockState(at)==cup,"no kingfisher pin over a robin egg");
        } finally {
            level.setBlockAndUpdate(at.below(),below);
            level.setBlockAndUpdate(at,old);
        }
        helper.succeed();
    }

    @GameTest
    public void kingfisherChickResumesAtOpenBankAndReleasesAfterCollapse(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,3,3));
        var old=level.getBlockState(at);
        var bank=BirdBurrowBlock.carved(Blocks.DIRT.defaultBlockState(),Direction.EAST,BirdEggs.Species.KINGFISHER);
        var used=BirdBurrowBlock.withEggs(bank,0);
        var chick=FaunaTwoContent.KINGFISHER.create(level,EntitySpawnReason.BREEDING);
        var copy=FaunaTwoContent.KINGFISHER.create(level,EntitySpawnReason.LOAD);
        try {
            level.setBlockAndUpdate(at,used);
            chick.setAge(EggClock.CHICK_AGE);
            chick.snapTo(BirdBurrowBlock.chickSpot(at,bank,net.minecraft.util.RandomSource.create(9)));
            var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
            chick.saveWithoutId(out);
            copy.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),out.buildResult()));
            var goals=copy.getGoalSelector();
            goals.tick();
            var pin=copy.pinPoint();
            helper.assertTrue(pin!=null&&BlockPos.containing(pin).equals(at.east())&&!copy.isPushable(),
                    "reloaded hatchling settles outside the solid bank");
            level.setBlockAndUpdate(at,used.setValue(BirdBurrowBlock.HATCH,EggClock.VERY_CRACKED));
            goals.tick();
            helper.assertTrue(pin.equals(copy.pinPoint()),"ordinary aging keeps the same perch");
            level.setBlockAndUpdate(at,BirdBurrowBlock.collapsed(used));
            goals.tick();
            helper.assertTrue(copy.pinPoint()==null&&copy.isPushable(),"collapsed bank releases the chick");
        } finally {
            level.setBlockAndUpdate(at,old);
        }
        helper.succeed();
    }

    private static DefendNestGoal scrapeDefence(Penguin bird) {
        return bird.getGoalSelector().getAvailableGoals().stream().map(w->w.getGoal())
                .filter(DefendNestGoal.class::isInstance).map(DefendNestGoal.class::cast).findFirst().orElseThrow();
    }

    @GameTest
    public void adelieYieldsReoccupiedScrape(GameTestHelper helper) {
        var level=helper.getLevel();
        var nest=helper.absolutePos(new BlockPos(3,2,3));
        var floor=level.getBlockState(nest.below());
        var original=level.getBlockState(nest);
        var type=PenguinContent.ADELIE_PENGUIN;
        var back=type.create(level,EntitySpawnReason.LOAD);
        var owner=type.create(level,EntitySpawnReason.COMMAND);
        var thief=type.create(level,EntitySpawnReason.COMMAND);
        var active=scrapeDefence(owner);
        try {
            level.setBlockAndUpdate(nest.below(),Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(nest,Nests.nest(BirdNestBlock.Kind.SCRAPE,BirdEggs.Species.PENGUIN)
                    .setValue(BirdNestBlock.BUILT,BirdNestBlock.STAGES).setValue(BirdNestBlock.EGGS,1));
            // A returning adult remembers its nest address after its claim has expired.
            var saved=new CompoundTag();
            saved.putInt("NestX",nest.getX());
            saved.putInt("NestY",nest.getY());
            saved.putInt("NestZ",nest.getZ());
            back.readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),saved));
            var pebble=new CompoundTag();
            pebble.putBoolean("Pebble",true);
            thief.readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),pebble));
            owner.setNest(nest);
            back.snapTo(Vec3.atCenterOf(nest.west()));
            owner.snapTo(Vec3.atCenterOf(nest.east()));
            thief.snapTo(Vec3.atCenterOf(nest));
            helper.assertTrue(nest.equals(back.nest())&&level.addFreshEntity(thief),"old address and pebble thief");
            helper.assertTrue(NestClaims.claim(level,nest,owner.getUUID(),owner.mate()),"replacement clutch claimed");
            helper.assertTrue(active.canUse(),"current owner defends");
            active.start();
            helper.assertTrue(active.canContinueToUse()&&owner.getTarget()==thief,"owner pursues the pebble thief");
            helper.assertFalse(scrapeDefence(back).canUse(),"stale address cannot defend another owner's clutch");
            NestClaims.release(level,nest,owner.getUUID(),owner.mate());
            helper.assertTrue(NestClaims.claim(level,nest,back.getUUID(),back.mate()),"ownership changed during defence");
            helper.assertFalse(active.canContinueToUse(),"former owner must abandon the chase");
            active.stop();
            helper.assertTrue(owner.getTarget()==null&&!NestClaims.free(level,nest,owner.getUUID(),owner.mate()),
                    "target cleared and new claim preserved");
        } finally {
            active.stop();
            NestClaims.release(level,nest,back.getUUID(),back.mate());
            NestClaims.release(level,nest,owner.getUUID(),owner.mate());
            thief.discard();
            owner.discard();
            back.discard();
            level.setBlockAndUpdate(nest,original);
            level.setBlockAndUpdate(nest.below(),floor);
        }
        helper.succeed();
    }

    @GameTest
    public void adelieReleasesDismantledBroodScrape(GameTestHelper helper) {
        var level=helper.getLevel();
        var nest=helper.absolutePos(new BlockPos(3,2,3));
        var floor=level.getBlockState(nest.below());
        var original=level.getBlockState(nest);
        var parent=PenguinContent.ADELIE_PENGUIN.create(level,EntitySpawnReason.COMMAND);
        parent.snapTo(Vec3.atBottomCenterOf(nest.west()));
        parent.setNest(nest);
        var goal=parent.nestingPhase();
        try {
            level.setBlockAndUpdate(nest.below(),Blocks.STONE.defaultBlockState());
            var eggs=Nests.nest(BirdNestBlock.Kind.SCRAPE,BirdEggs.Species.PENGUIN)
                    .setValue(BirdNestBlock.BUILT,BirdNestBlock.STAGES)
                    .setValue(BirdNestBlock.EGGS,2).setValue(BirdNestBlock.HATCH,EggClock.VERY_CRACKED);
            level.setBlockAndUpdate(nest,eggs);
            helper.assertTrue(goal.canUse(),"resume the clutch");
            goal.start();
            for(int i=0;i<=NestingGoal.LOOK_EVERY&&!parent.sitting();i++)goal.tick();
            helper.assertTrue(parent.sitting()&&NestClaims.claimed(level,nest),"incubating claimed scrape");
            level.setBlockAndUpdate(nest,Nests.withEggs(eggs,0));
            org.realisticworldgen.fabric.bird.NestLedger.touch(level,nest);
            goal.tick();
            helper.assertTrue(goal.phase()==NestingGoal.Phase.BROOD,"empty bed remains after hatch");
            level.setBlockAndUpdate(nest,Blocks.STONE.defaultBlockState());
            for(int i=0;i<NestingGoal.HOLD_EVERY&&goal.canContinueToUse();i++)goal.tick();
            helper.assertFalse(NestClaims.claimed(level,nest),"dismantled scrape must not renew its claim");
            var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
            parent.addAdditionalSaveData(out);
            helper.assertTrue(!goal.canContinueToUse()&&parent.nest()==null&&!out.buildResult().contains("NestY")
                    &&level.getBlockState(nest).is(Blocks.STONE),"forget the address and keep the replacement");
        } finally {
            NestClaims.release(level,nest,parent.getUUID(),parent.mate());
            parent.discard();
            level.setBlockAndUpdate(nest,original);
            org.realisticworldgen.fabric.bird.NestLedger.touch(level,nest);
            level.setBlockAndUpdate(nest.below(),floor);
        }
        helper.succeed();
    }

    @GameTest
    public void kingfisherStopsDefendingRemovedNest(GameTestHelper helper) {nestDefence(helper,"removed");}
    @GameTest
    public void kingfisherLeavesOwlNestDefenceToOwls(GameTestHelper helper) {nestDefence(helper,"owl");}
    @GameTest
    public void kingfisherStopsDefendingLostEgg(GameTestHelper helper) {nestDefence(helper,"empty");}
    @GameTest
    public void kingfisherDefencePreservesNewTarget(GameTestHelper helper) {nestDefence(helper,"target");}
    @GameTest
    public void kingfisherDefendsItsOwnEgg(GameTestHelper helper) {nestDefence(helper,"egg");}
    @GameTest
    public void kingfisherDefendsHatchedChick(GameTestHelper helper) {nestDefence(helper,"chick");}
    @GameTest
    public void kingfisherStopsAfterLosingChick(GameTestHelper helper) {nestDefence(helper,"death");}

    private static void nestDefence(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var nest=helper.absolutePos(new BlockPos(3,3,3));
        var bank=BirdContent.BIRD_BURROW.defaultBlockState().setValue(BirdBurrowBlock.FACING,Direction.EAST)
                .setValue(BirdBurrowBlock.SPECIES,BirdEggs.Species.KINGFISHER).setValue(BirdBurrowBlock.EGGS,1);
        level.setBlockAndUpdate(nest,bank);
        var bird=FaunaTwoContent.KINGFISHER.create(level,EntitySpawnReason.NATURAL);
        bird.snapTo(Vec3.atBottomCenterOf(nest.east()));
        bird.setNest(nest);
        var fox=EntityTypes.FOX.create(level,EntitySpawnReason.NATURAL);
        fox.snapTo(Vec3.atBottomCenterOf(nest.east(2)));
        var chick=FaunaTwoContent.KINGFISHER.create(level,EntitySpawnReason.NATURAL);
        chick.snapTo(bird.position());
        chick.setAge(-50);
        var goal=new DefendNestGoal(bird,bird,6,e->e==fox);
        helper.assertTrue(level.addFreshEntity(fox),"fox beside the nest");
        try {
            helper.assertTrue(goal.canUse(),"nest has an egg to defend");
            goal.start();
            helper.assertTrue(bird.getTarget()==fox,"defending against the fox");
            if(change.equals("target")) {
                var other=EntityTypes.FOX.create(level,EntitySpawnReason.NATURAL);
                bird.setTarget(other);
                goal.stop();
                goal.stop();
                helper.assertTrue(bird.getTarget()==other,"new target preserved through repeated cleanup");
            } else {
                switch(change) {
                    case "removed"->level.setBlockAndUpdate(nest,Blocks.AIR.defaultBlockState());
                    case "owl"->level.setBlockAndUpdate(nest,bank.setValue(BirdBurrowBlock.FACING,Direction.UP)
                            .setValue(BirdBurrowBlock.SPECIES,BirdEggs.Species.BURROWING_OWL));
                    case "empty","chick","death"->{
                        level.setBlockAndUpdate(nest,bank.setValue(BirdBurrowBlock.EGGS,0));
                        if(!change.equals("empty"))helper.assertTrue(level.addFreshEntity(chick),"chick at nest");
                        if(change.equals("death")) {
                            helper.assertTrue(goal.canContinueToUse(),"live chick defended");
                            chick.setHealth(0);
                        }
                    }
                    case "egg"->{}
                    default->throw new IllegalArgumentException(change);
                }
                float health=fox.getHealth();
                bird.getRandom().setSeed(0);
                goal.tick();
                if(change.equals("egg")||change.equals("chick")) {
                    helper.assertTrue(goal.canContinueToUse(),"defence continues");
                    helper.assertTrue(fox.getHealth()<health,"defender strikes intruder");
                } else {
                    helper.assertTrue(fox.getHealth()==health,"no strike after losing the nest or egg");
                    helper.assertFalse(goal.canContinueToUse(),"defence ended");
                }
                goal.stop();
                helper.assertTrue(bird.getTarget()==null,"intruder released");
            }
        } finally {fox.discard();chick.discard();}
        helper.succeed();
    }

    @GameTest
    public void kingfisherAbandonsReplacedNestBeforeLaying(GameTestHelper helper) {
        var level=helper.getLevel();
        var nest=helper.absolutePos(new BlockPos(3,3,3));
        var bank=BirdContent.BIRD_BURROW.defaultBlockState().setValue(BirdBurrowBlock.FACING,Direction.EAST)
                .setValue(BirdBurrowBlock.SPECIES,BirdEggs.Species.KINGFISHER);
        var ground=bank.setValue(BirdBurrowBlock.FACING,Direction.UP)
                .setValue(BirdBurrowBlock.SPECIES,BirdEggs.Species.BURROWING_OWL);
        for(int eggs:new int[]{-1,0,1}) {
            var bird=FaunaTwoContent.KINGFISHER.create(level,EntitySpawnReason.NATURAL);
            var mate=FaunaTwoContent.KINGFISHER.create(level,EntitySpawnReason.NATURAL);
            bird.snapTo(Vec3.atBottomCenterOf(nest.east()));
            mate.snapTo(Vec3.atBottomCenterOf(nest.east(2)));
            helper.assertTrue(level.addFreshEntity(mate),"mate nearby");
            bird.setMate(mate.getUUID());
            bird.setNest(nest);
            level.setBlockAndUpdate(nest,bank);
            var goal=new NestingGoal(bird,bird);
            try {
                goal.start();
                goal.tick();
                helper.assertTrue(goal.phase()==NestingGoal.Phase.LAY,"kingfisher claimed bank burrow");
                if(eggs>=0)level.setBlockAndUpdate(nest,ground.setValue(BirdBurrowBlock.EGGS,eggs));
                for(int i=0;i<NestingGoal.LOOK_EVERY/4&&goal.phase()==NestingGoal.Phase.LAY;i++)goal.tick();
                var state=level.getBlockState(nest);
                if(eggs<0)helper.assertTrue(state.getValue(BirdBurrowBlock.EGGS)==1,"egg laid in own burrow");
                else {
                    helper.assertTrue(state.getValue(BirdBurrowBlock.SPECIES)==BirdEggs.Species.BURROWING_OWL
                            &&state.getValue(BirdBurrowBlock.EGGS)==eggs,"owl burrow left intact, got "+state);
                    helper.assertTrue(bird.nest()==null&&goal.phase()==NestingGoal.Phase.SITE,"old claim abandoned");
                    var owl=java.util.UUID.randomUUID();
                    helper.assertTrue(NestClaims.claim(level,nest,owl,null),"replacement available to a different pair");
                    NestClaims.release(level,nest,owl,null);
                }
            } finally {
                NestClaims.release(level,nest,bird.getUUID(),mate.getUUID());
                mate.discard();
            }
        }
        helper.succeed();
    }

    private static void checkAdultRide(GameTestHelper helper,EntityType<? extends AgeableMob> type) {
        var level=helper.getLevel();
        var at=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,3,3)));
        var adult=type.create(level,EntitySpawnReason.NATURAL);
        var mother=type.create(level,EntitySpawnReason.NATURAL);
        adult.snapTo(at);
        mother.snapTo(at);
        adult.setAge(-40);
        helper.assertTrue(adult.startRiding(mother),"young boarded mother");
        adult.setAge(0);
        adult.rideTick();
        helper.assertFalse(adult.isPassenger(),"grown child dismounted mother");
        var boat=EntityTypes.OAK_BOAT.create(level,EntitySpawnReason.COMMAND);
        boat.snapTo(at);
        var rider=type.create(level,EntitySpawnReason.NATURAL);
        rider.snapTo(at);
        helper.assertTrue(rider.startRiding(boat),"adult boarded boat");
        rider.rideTick();
        helper.assertTrue(rider.getVehicle()==boat,"adult stayed on boat");
        rider.stopRiding();
        helper.succeed();
    }

    @GameTest
    public void grownOpossumLeavesMotherAndStaysOnBoat(GameTestHelper helper) {
        checkAdultRide(helper,OpossumContent.TYPE);
    }

    @GameTest
    public void grownGorillaLeavesMotherAndStaysOnBoat(GameTestHelper helper) {
        checkAdultRide(helper,GorillaContent.TYPE);
    }

    @GameTest
    public void parentRideIgnoresUnrelatedMounts(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,3,3)));
        var horse=EntityTypes.HORSE.create(level,EntitySpawnReason.COMMAND);
        var pup=OpossumContent.TYPE.create(level,EntitySpawnReason.NATURAL);
        horse.snapTo(at);
        pup.snapTo(at);
        pup.setAge(-40);
        helper.assertTrue(pup.startRiding(horse,true,false),"pup on horse");
        var ride=new RideParentGoal(pup,1.2,12);
        helper.assertFalse(ride.canUse(),"a horse cannot be an opossum parent");
        pup.stopRiding();
        helper.succeed();
    }

    @GameTest
    public void parentRideCleanupPreservesNewVehicle(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,3,3)));
        var mother=OpossumContent.TYPE.create(level,EntitySpawnReason.NATURAL);
        var pup=OpossumContent.TYPE.create(level,EntitySpawnReason.NATURAL);
        mother.snapTo(at);
        pup.snapTo(at);
        pup.setAge(-40);
        helper.assertTrue(pup.startRiding(mother),"pup boarded mother");
        var ride=new RideParentGoal(pup,1.2,12);
        helper.assertTrue(ride.canUse(),"parent ride active");
        ride.start();
        var boat=EntityTypes.OAK_BOAT.create(level,EntitySpawnReason.COMMAND);
        boat.snapTo(at);
        helper.assertTrue(pup.startRiding(boat,true,false),"pup changed to boat");
        mother.discard();
        helper.assertFalse(ride.canContinueToUse(),"mother removed");
        ride.stop();
        ride.stop();
        helper.assertTrue(pup.getVehicle()==boat,"old parent ride cannot dismount a new ride");
        pup.stopRiding();
        helper.succeed();
    }

    @GameTest
    public void ambientBirdsKeepTheirOriginAndFamily(GameTestHelper helper) {
        var level=helper.getLevel();
        for(String id:new String[]{"barn_owl","snowy_owl","burrowing_owl","robin","canary","canyon_wren",
                "ptarmigan","kingfisher","maleo","hummingbird","dipper"}) {
            var type=BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.fromNamespaceAndPath("realistic_worldgen",id)).orElseThrow();
            var egg=(PerchBird)type.create(level,EntitySpawnReason.SPAWN_ITEM_USE);
            helper.assertFalse(reloadBird(helper,egg).removeWhenFarAway(129*129),id+" unmarked bird stays");
            var wild=(PerchBird)type.create(level,EntitySpawnReason.NATURAL);
            VanillaWildlife.prepare(wild,level);
            helper.assertTrue(wild.removeWhenFarAway(129*129),id+" natural adult uses ambient rules");
            var copy=reloadBird(helper,wild);
            helper.assertTrue(copy.removeWhenFarAway(129*129),id+" natural origin survives a save");
            copy.setMate(egg.getUUID());
            helper.assertFalse(copy.removeWhenFarAway(129*129),id+" mate protected");
            copy.setMate(null);
            copy.setNest(new BlockPos(4,2,4));
            helper.assertFalse(copy.removeWhenFarAway(129*129),id+" nest protected");
            wild.setCustomName(Component.literal("Pip"));
            helper.assertFalse(wild.removeWhenFarAway(129*129),id+" named bird stays");
        }
        helper.succeed();
    }

    private static PerchBird reloadBird(GameTestHelper helper,PerchBird bird) {
        var level=helper.getLevel();
        var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        helper.assertTrue(bird.save(out),"bird saved");
        var input=TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),out.buildResult());
        var copy=EntityType.loadEntityRecursive(input,level,EntitySpawnReason.LOAD,EntityProcessor.NOP);
        helper.assertTrue(copy instanceof PerchBird&&copy.getUUID().equals(bird.getUUID()),"same bird restored");
        return (PerchBird)copy;
    }

    private static void checkBurrowReload(GameTestHelper helper,PerchBird bird,BirdEggs.Species species,Direction facing) {
        var level=helper.getLevel();
        var nest=helper.absolutePos(new BlockPos(3,3,3));
        var burrow=BirdContent.BIRD_BURROW;
        level.setBlockAndUpdate(nest,burrow.defaultBlockState().setValue(BirdBurrowBlock.SPECIES,species)
                .setValue(BirdBurrowBlock.FACING,facing));
        bird.snapTo(Vec3.atBottomCenterOf(nest.relative(facing)));
        bird.setNest(nest);
        bird.setSitting(true);
        helper.assertTrue(bird.getGravity()==0&&bird.isInvisible()&&bird.noPhysics,"bird went inside");
        level.setBlockAndUpdate(nest,Blocks.AIR.defaultBlockState());
        var copy=reloadBird(helper,bird);
        copy.getGoalSelector().removeAllGoals(goal->true);
        copy.aiStep();
        helper.assertTrue(copy.getGravity()>0&&!copy.isInvisible()&&!copy.noPhysics,"reloaded bird falls outside missing burrow");
        helper.succeed();
    }

    @GameTest
    public void kingfisherRegainsGravityAfterBurrowReload(GameTestHelper helper) {
        checkBurrowReload(helper,FaunaTwoContent.KINGFISHER.create(helper.getLevel(),EntitySpawnReason.NATURAL),
                BirdEggs.Species.KINGFISHER,Direction.EAST);
    }

    @GameTest
    public void owlRegainsGravityAfterBurrowReload(GameTestHelper helper) {
        checkBurrowReload(helper,FaunaTwoContent.BURROWING_OWL.create(helper.getLevel(),EntitySpawnReason.NATURAL),
                BirdEggs.Species.BURROWING_OWL,Direction.UP);
    }

    @GameTest
    public void owlNeedsAClearBurrowEntryBeforeHiding(GameTestHelper helper) {
        var level=helper.getLevel();
        var nest=helper.absolutePos(new BlockPos(3,3,3));
        var mouth=nest.above();
        var start=Vec3.atBottomCenterOf(mouth.east(2));
        level.setBlockAndUpdate(nest.east(),Blocks.DIRT.defaultBlockState());
        level.setBlockAndUpdate(nest.east(2),Blocks.DIRT.defaultBlockState());
        level.setBlockAndUpdate(nest,BirdContent.BIRD_BURROW.defaultBlockState()
                .setValue(BirdBurrowBlock.SPECIES,BirdEggs.Species.BURROWING_OWL).setValue(BirdBurrowBlock.FACING,Direction.UP));
        var owl=FaunaTwoContent.BURROWING_OWL.create(level,EntitySpawnReason.NATURAL);
        owl.setNest(nest);
        owl.snapTo(start);
        for(var obstacle:new BlockPos[]{mouth,mouth.east()}) {
            level.setBlockAndUpdate(obstacle,Blocks.SANDSTONE.defaultBlockState());
            owl.setSitting(true);
            helper.assertTrue(!owl.inBurrow()&&!owl.noPhysics&&!owl.isInvisible()&&owl.position().equals(start),
                    "a blocked entrance or approach must not hide the owl");
            owl=(BurrowingOwl)reloadBird(helper,owl);
            helper.assertTrue(owl.position().equals(start)&&level.noBlockCollision(owl,owl.getBoundingBox()),
                    "the saved owl stayed on the clear side");
            level.setBlockAndUpdate(obstacle,Blocks.AIR.defaultBlockState());
        }
        var boat=EntityTypes.OAK_BOAT.create(level,EntitySpawnReason.COMMAND);
        boat.snapTo(start);
        helper.assertTrue(owl.startRiding(boat,true,false),"owl boarded");
        owl.setSitting(true);
        helper.assertTrue(owl.isPassenger()&&!owl.inBurrow()&&owl.position().equals(start),"no hiding while aboard");
        owl.stopRiding();
        owl.snapTo(start);
        owl.setSitting(true);
        helper.assertTrue(owl.inBurrow()&&owl.position().equals(Vec3.atBottomCenterOf(mouth)),"open route into the same burrow");
        helper.succeed();
    }

    @GameTest
    public void kingfisherLeavesAnOwlBurrow(GameTestHelper helper) {
        var level=helper.getLevel();
        var nest=helper.absolutePos(new BlockPos(3,3,3));
        var burrow=BirdContent.BIRD_BURROW;
        level.setBlockAndUpdate(nest,burrow.defaultBlockState().setValue(BirdBurrowBlock.SPECIES,BirdEggs.Species.KINGFISHER)
                .setValue(BirdBurrowBlock.FACING,Direction.EAST));
        var bird=FaunaTwoContent.KINGFISHER.create(level,EntitySpawnReason.NATURAL);
        bird.getGoalSelector().removeAllGoals(goal->true);
        bird.setNest(nest);
        bird.setSitting(true);
        helper.assertTrue(bird.inBurrow(),"inside the bank burrow");
        level.setBlockAndUpdate(nest,burrow.defaultBlockState().setValue(BirdBurrowBlock.SPECIES,BirdEggs.Species.BURROWING_OWL)
                .setValue(BirdBurrowBlock.FACING,Direction.UP));
        bird.aiStep();
        bird.setSitting(true);
        helper.assertTrue(!bird.inBurrow()&&!bird.isInvisible()&&!bird.noPhysics,"owl burrow cannot hide a kingfisher");
        helper.succeed();
    }

    @GameTest
    public void reloadedOwlClearsAnUndeliverableCatch(GameTestHelper helper) {
        var bird=FaunaTwoContent.BURROWING_OWL.create(helper.getLevel(),EntitySpawnReason.NATURAL);
        bird.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,3,3))));
        bird.setCarrying(true);
        var copy=reloadBird(helper,bird);
        helper.assertTrue(copy.carryingFood(),"catch restored");
        copy.getGoalSelector().removeAllGoals(goal->true);
        copy.aiStep();
        helper.assertFalse(copy.carryingFood(),"owl no longer waiting on an absent brood");
        helper.succeed();
    }

    @GameTest
    public void reloadedKingfisherFinishesItsCatch(GameTestHelper helper) {
        var bird=FaunaTwoContent.KINGFISHER.create(helper.getLevel(),EntitySpawnReason.NATURAL);
        bird.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,3,3))));
        bird.setCarrying(true);
        var copy=(Kingfisher)reloadBird(helper,bird);
        helper.assertTrue(copy.carrying(),"catch restored");
        copy.getGoalSelector().removeAllGoals(goal->true);
        for(int i=0;i<=PlungeRules.BEAT_SWING_TICKS*PlungeRules.BEAT_SWINGS+2;i++) {copy.tickCount++;copy.aiStep();}
        helper.assertFalse(copy.carrying(),"bird swallowed its own catch");
        helper.succeed();
    }

    @GameTest
    public void owlRechecksPreyDuringItsDrop(GameTestHelper helper) {
        var level=helper.getLevel();
        long originalClock=level.getDefaultClockTime();
        try {
            helper.setTime(6000);
            var at=helper.absolutePos(new BlockPos(3,3,3));
            level.setBlockAndUpdate(at.below(),Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(at.below().east(),Blocks.STONE.defaultBlockState());
            for(boolean leaving:new boolean[]{false,true}) {
                var bird=FaunaTwoContent.BURROWING_OWL.create(level,EntitySpawnReason.NATURAL);
                bird.snapTo(Vec3.atBottomCenterOf(at));
                bird.setOnGround(true);
                bird.getGoalSelector().removeAllGoals(goal->true);
                bird.relieved();
                bird.tickCount=HoverDropRules.SCAN_EVERY;
                var worm=SmallFaunaContent.EARTHWORM.create(level,EntitySpawnReason.NATURAL);
                worm.snapTo(Vec3.atBottomCenterOf(at.east()));
                helper.assertTrue(level.addFreshEntity(worm),"worm in reach");
                try {
                    for(int i=0;i<5&&bird.hoverPoint()==null;i++) {
                        bird.tickCount++;bird.aiStep();bird.flight().stop();
                    }
                    helper.assertTrue(bird.hoverPoint()!=null,"owl hovering over a worm");
                    for(int i=0;i<=HoverDropRules.HOVER_HOLD_MOST&&bird.hoverPoint()!=null;i++) {
                        bird.tickCount++;bird.aiStep();
                    }
                    helper.assertTrue(bird.hoverPoint()==null&&worm.isAlive(),"drop started");
                    if(leaving)worm.leave();
                    for(int i=0;i<HoverDropRules.DROP_MOST;i++) {bird.tickCount++;bird.aiStep();}
                    if(leaving)helper.assertTrue(worm.isAlive(),"owl spares a worm that started leaving");
                    else helper.assertTrue(worm.isRemoved(),"owl caught the available worm");
                } finally {
                    Spots.Claims.of(level).release(at.east(),HoverDropRules.CLAIM_PREY,bird.getUUID());
                    if(!worm.isRemoved())worm.discard();
                }
            }
        } finally {
            helper.setTime(originalClock);
        }
        helper.succeed();
    }

    @GameTest
    public void gliderStaysWhenOrdered(GameTestHelper helper) {gliderStay(helper,"present");}
    @GameTest
    public void gliderStaysAfterOwnerDeath(GameTestHelper helper) {gliderStay(helper,"death");}
    @GameTest
    public void gliderStaysAfterReload(GameTestHelper helper) {gliderStay(helper,"reload");}
    @GameTest
    public void gliderCanReturnToDenWhenReleased(GameTestHelper helper) {gliderStay(helper,"release");}

    private static void gliderStay(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(1,3,3));
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(Vec3.atBottomCenterOf(at));
        var glider=GliderContent.SUGAR_GLIDER.create(level,EntitySpawnReason.COMMAND);
        glider.snapTo(owner.position());
        glider.keep(at.east(5));
        glider.tame(owner);
        glider.mobInteract(owner,InteractionHand.MAIN_HAND);
        helper.assertTrue(glider.isOrderedToSit(),"owner ordered a stay");
        var visitor=helper.makeMockPlayer(GameType.SURVIVAL);
        glider.mobInteract(visitor,InteractionHand.MAIN_HAND);
        helper.assertTrue(glider.isOrderedToSit(),"visitor cannot release the pet");
        if(change.equals("death")) {
            owner.setHealth(0);
            helper.assertFalse(owner.isAlive(),"owner died");
        } else if(change.equals("release")) {
            glider.mobInteract(owner,InteractionHand.MAIN_HAND);
            helper.assertFalse(glider.isOrderedToSit(),"owner released the pet");
        }
        if(change.equals("reload")||change.equals("release")) {
            var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
            helper.assertTrue(glider.save(out),"saved pet");
            var in=TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),out.buildResult());
            glider=(SugarGlider)EntityType.loadEntityRecursive(in,level,EntitySpawnReason.LOAD,EntityProcessor.NOP);
            helper.assertTrue(glider.isTame()&&glider.getOwnerReference().matches(owner),"owner survived reload");
        }
        glider.setOnGround(true);
        var selector=glider.getGoalSelector();
        // Let the real den behaviour compete for movement at any time of day.
        selector.addGoal(4,new ColonyDenGoal(glider,glider,glider,1.1,()->true));
        selector.tick();
        boolean goingHome=selector.getAvailableGoals().stream()
                .anyMatch(g->g.isRunning()&&g.getGoal() instanceof ColonyDenGoal);
        if(change.equals("release"))helper.assertTrue(goingHome,"released pet can seek its den while owner is away");
        else {
            helper.assertTrue(glider.isOrderedToSit()&&glider.isInSittingPose(),"stay order retained");
            helper.assertFalse(goingHome,"sitting pet cannot start walking to its den");
        }
        helper.succeed();
    }

    @GameTest
    public void gliderGivesUpAfterRejectedBoarding(GameTestHelper helper) {
        var level=helper.getLevel();
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,3,3))));
        var glider=GliderContent.SUGAR_GLIDER.create(level,EntitySpawnReason.COMMAND);
        glider.snapTo(owner.position());
        var ride=new RideShoulderGoal(glider,glider,()->owner,1.2,()->!glider.isOrderedToSit());
        helper.assertTrue(ride.canUse(),"owner in reach");
        ride.start();
        ride.tick();
        helper.assertTrue(glider.getVehicle()==owner||!ride.canContinueToUse(),"rejected boarding frees the movement goal");
        ride.stop();
        helper.assertFalse(glider.isPassenger(),"shoulder released");
        helper.succeed();
    }

    @GameTest
    public void gliderShoulderLeavesOtherVehiclesAlone(GameTestHelper helper) {
        var level=helper.getLevel();
        var owner=helper.makeMockPlayer(GameType.SURVIVAL);
        owner.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,3,3))));
        var glider=GliderContent.SUGAR_GLIDER.create(level,EntitySpawnReason.COMMAND);
        glider.snapTo(owner.position());
        var ride=new RideShoulderGoal(glider,glider,()->owner,1.2,()->true);
        helper.assertTrue(ride.canUse(),"owner in reach");
        ride.start();
        var boat=EntityTypes.OAK_BOAT.create(level,EntitySpawnReason.COMMAND);
        boat.snapTo(glider.position());
        helper.assertTrue(glider.startRiding(boat,true,false),"glider boarded a boat before climbing");
        ride.tick();
        ride.stop();
        ride.stop();
        helper.assertTrue(glider.getVehicle()==boat,"shoulder cleanup leaves glider aboard");
        var fresh=new RideShoulderGoal(glider,glider,()->owner,1.2,()->true);
        helper.assertFalse(fresh.canUse(),"boat is not the owner's shoulder");
        glider.stopRiding();
        helper.succeed();
    }

    @GameTest
    public void kingfisherChecksTheFishAtSplashdown(GameTestHelper helper) {
        var level=helper.getLevel();
        // Isolate the capped prey scan and flush radius from adjacent mock players and mobs.
        var perch=helper.absolutePos(new BlockPos(3,184,3));
        var water=perch.below(2).east();
        var previousWater=level.getBlockState(water);
        var previousBank=level.getBlockState(perch.below());
        helper.assertTrue(previousWater.isAir()&&previousBank.isAir(),"clear dive fixture");
        // A reused GameTest world can enter the birds' sleeping hours.
        long originalClock=level.getDefaultClockTime();
        try {
            helper.setTime(6000);
            level.setBlockAndUpdate(perch.below(),Blocks.STONE.defaultBlockState());
            var claims=Spots.Claims.of(level);
            for(String change:new String[]{"wild","named","dry","riding"}) {
                level.setBlockAndUpdate(water,Blocks.WATER.defaultBlockState());
                var fish=SculpinContent.SCULPIN.create(level,EntitySpawnReason.NATURAL);
                fish.getAttribute(Attributes.SCALE).setBaseValue(.75);
                fish.snapTo(Vec3.atBottomCenterOf(water));
                fish.setNoAi(true);
                helper.assertTrue(level.addFreshEntity(fish),"sculpin added");
                var bird=FaunaTwoContent.KINGFISHER.create(level,EntitySpawnReason.COMMAND);
                try {
                    fish.tick();
                    fish.snapTo(Vec3.atCenterOf(water));
                    bird.snapTo(Vec3.atBottomCenterOf(perch));
                    bird.setOnGround(true);
                    bird.getGoalSelector().removeAllGoals(goal->true);
                    bird.relieved();
                    bird.tickCount=PlungeRules.SCAN_EVERY;
                    bird.getRandom().setSeed(43);
                    for(int i=0;i<3&&claims.free(water,PlungeRules.CLAIM,fish.getUUID(),1,level.getGameTime());i++) {
                        bird.tickCount++;bird.aiStep();
                    }
                    helper.assertFalse(claims.free(water,PlungeRules.CLAIM,fish.getUUID(),1,level.getGameTime()),"dive started "+change);
                    switch(change) {
                        case "named"->fish.setCustomName(Component.literal("Pebble"));
                        case "dry"->level.setBlockAndUpdate(water,Blocks.AIR.defaultBlockState());
                        case "riding"->{
                            var boat=EntityTypes.OAK_BOAT.create(level,EntitySpawnReason.COMMAND);
                            boat.snapTo(fish.position());
                            helper.assertTrue(fish.startRiding(boat,true,false),"sculpin in boat");
                        }
                    }
                    for(int i=0;i<PlungeRules.DIVE_MOST;i++) {bird.tickCount++;bird.aiStep();}
                    helper.assertTrue(claims.free(water,PlungeRules.CLAIM,fish.getUUID(),1,level.getGameTime()),"dive released its claim");
                    if(change.equals("wild"))helper.assertTrue(bird.carrying()&&fish.isRemoved(),"control dive caught the sculpin");
                    else helper.assertTrue(!bird.carrying()&&fish.isAlive(),"abandoned "+change+" fish");
                } finally {
                    claims.release(water,PlungeRules.CLAIM,bird.getUUID());
                    if(!fish.isRemoved())fish.discard();
                }
            }
        } finally {
            helper.setTime(originalClock);
            level.setBlock(water,previousWater,18);
            level.setBlock(perch.below(),previousBank,18);
        }
        helper.succeed();
    }

    // This is a catch-transfer fixture. Keep the heron away from players and predators in
    // adjacent tests, and run it in daylight so a roost search cannot interrupt the strike.
    private static final class Shallows implements AutoCloseable {
        private final GameTestHelper helper;
        private final BlockPos at;
        private final net.minecraft.world.level.block.state.BlockState floor,water;
        private final long clock;

        Shallows(GameTestHelper helper) {
            this.helper=helper;
            var level=helper.getLevel();
            at=helper.absolutePos(new BlockPos(3,147,3));
            floor=level.getBlockState(at.below());
            water=level.getBlockState(at.east());
            clock=level.getDefaultClockTime();
        }
        @Override public void close() {
            helper.setTime(clock);
            helper.getLevel().setBlock(at.east(),water,18);
            helper.getLevel().setBlock(at.below(),floor,18);
        }
    }

    private static Heron strikingHeron(GameTestHelper helper,AbstractFish fish,BlockPos at) {
        var level=helper.getLevel();
        helper.setTime(6000);
        level.setBlockAndUpdate(at.below(),Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(at.east(),Blocks.WATER.defaultBlockState());
        fish.snapTo(Vec3.atBottomCenterOf(at.east()));
        fish.setNoAi(true);
        helper.assertTrue(level.addFreshEntity(fish),"fish in the shallows");
        fish.tick();
        helper.assertTrue(fish.isInWater(),"cod submerged before the hunt");
        var bird=HeronContent.HERON.create(level,EntitySpawnReason.COMMAND);
        bird.getRandom().setSeed(43);
        var data=new CompoundTag();
        data.putInt("Fed",0);
        bird.readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data));
        bird.snapTo(Vec3.atBottomCenterOf(at));
        bird.getGoalSelector().removeAllGoals(goal->true);
        for(int i=0;i<=Heron.LOOK_EVERY&&bird.working()==Heron.Work.STAND;i++)bird.aiStep();
        helper.assertTrue(bird.working()==Heron.Work.STRIKE,"hungry heron found the fish, state "+bird.working()+", in water "+fish.isInWater());
        return bird;
    }

    @GameTest
    public void heronOnlyReleasesItsOwnCatch(GameTestHelper helper) {
        var level=helper.getLevel();
        var fish=EntityTypes.COD.create(level,EntitySpawnReason.NATURAL);
        var other=EntityTypes.OAK_BOAT.create(level,EntitySpawnReason.COMMAND);
        try(var pool=new Shallows(helper)) {
            var bird=strikingHeron(helper,fish,pool.at);
            for(int i=0;i<Heron.STRIKE_TICKS;i++)bird.aiStep();
            helper.assertTrue(fish.getVehicle()==bird,"heron caught wild cod");
            other.snapTo(fish.position());
            helper.assertTrue(fish.startRiding(other,true,false),"fish moved into a boat");
            bird.aiStep();
            helper.assertTrue(fish.getVehicle()==other&&bird.working()==Heron.Work.STAND,"boat keeps the escaped fish");
        } finally {fish.discard();other.discard();}
        helper.succeed();
    }

    @GameTest
    public void reloadedHeronReleasesTheSavedFish(GameTestHelper helper) {
        var level=helper.getLevel();
        var fish=EntityTypes.COD.create(level,EntitySpawnReason.NATURAL);
        try(var pool=new Shallows(helper)) {
            var bird=strikingHeron(helper,fish,pool.at);
            for(int i=0;i<Heron.STRIKE_TICKS;i++)bird.aiStep();
            helper.assertTrue(fish.getVehicle()==bird,"fish held before save");
            var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
            helper.assertTrue(bird.save(out.childrenList("Entities").addChild()),"heron saved");
            var input=TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),out.buildResult());
            var loaded=EntityType.loadEntitiesRecursive(input.childrenListOrEmpty("Entities"),level,EntitySpawnReason.LOAD).toList();
            helper.assertTrue(loaded.size()==2&&loaded.stream().anyMatch(e->e.getUUID().equals(fish.getUUID())
                    &&e.isAlive()&&!e.isPassenger()),"original catch restored free and alive");
            helper.assertTrue(loaded.stream().anyMatch(e->e instanceof Heron h&&h.working()==Heron.Work.STAND
                    &&!h.isVehicle()),"reloaded heron has no catch");
        } finally {fish.discard();}
        helper.succeed();
    }

    @GameTest
    public void heronDropsItsCatchWhenCalledToTheNest(GameTestHelper helper) {
        var fish=EntityTypes.COD.create(helper.getLevel(),EntitySpawnReason.NATURAL);
        try(var pool=new Shallows(helper)) {
            var bird=strikingHeron(helper,fish,pool.at);
            for(int i=0;i<Heron.STRIKE_TICKS;i++)bird.aiStep();
            helper.assertTrue(fish.getVehicle()==bird,"fish was in the beak");
            bird.goTo(bird.blockPosition().above(6));
            helper.assertTrue(bird.working()==Heron.Work.FLY&&fish.isAlive()&&!fish.isPassenger(),"flight released the catch");
        } finally {fish.discard();}
        helper.succeed();
    }

    @GameTest
    public void heronRespectsNameTagsDuringStrikeAndHold(GameTestHelper helper) {
        for(int tagAt:new int[]{0,Heron.STRIKE_TICKS,-1}) {
            var fish=EntityTypes.COD.create(helper.getLevel(),EntitySpawnReason.NATURAL);
            try(var pool=new Shallows(helper)) {
                var bird=strikingHeron(helper,fish,pool.at);
                float health=fish.getHealth();
                for(int i=0;i<Heron.STRIKE_TICKS+Heron.HOLD_TICKS+Heron.TURN_TICKS;i++) {
                    if(i==tagAt)fish.setCustomName(Component.literal("Fin"));
                    bird.aiStep();
                    if(bird.working()==Heron.Work.STAND)break;
                }
                if(tagAt<0)helper.assertTrue(fish.isRemoved()&&bird.working()==Heron.Work.SWALLOW,"wild cod still eaten");
                else helper.assertTrue(fish.isAlive()&&!fish.isPassenger()&&fish.getHealth()==health
                        &&bird.working()==Heron.Work.STAND,"name tag protects cod at tick "+tagAt);
            } finally {if(!fish.isRemoved())fish.discard();}
        }
        helper.succeed();
    }

    @GameTest
    public void foxDropsProtectedHaresAndKeepsReplacementTargets(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,3,3));
        var fox=EntityTypes.FOX.create(level,EntitySpawnReason.COMMAND);
        fox.snapTo(Vec3.atBottomCenterOf(at));
        var hare=SnowshoeHareContent.SNOWSHOE_HARE.create(level,EntitySpawnReason.NATURAL);
        hare.snapTo(Vec3.atBottomCenterOf(at.east()));
        helper.assertTrue(level.addFreshEntity(hare),"wild snowshoe hare");
        try {
            var hunt=new HareHuntGoal(fox,()->true);
            helper.assertTrue(hunt.canUse()&&fox.getTarget()==hare,"fox targeted hare");
            hunt.start();
            hare.setCustomName(Component.literal("Flake"));
            hunt.tick();
            helper.assertTrue(fox.getTarget()==null&&!hunt.canContinueToUse(),"new name cancels a pending chase");
            hunt.stop();
            hare.setCustomName(null);
            hunt=new HareHuntGoal(fox,()->true);
            helper.assertTrue(hunt.canUse(),"fresh chase");
            hunt.start();
            hunt.stop();
            helper.assertTrue(fox.getTarget()==null,"stopping a hunt also stops vanilla melee");
            hunt=new HareHuntGoal(fox,()->true);
            helper.assertTrue(hunt.canUse(),"fox can hunt again");
            hunt.start();
            var replacement=EntityTypes.RABBIT.create(level,EntitySpawnReason.NATURAL);
            fox.setTarget(replacement);
            hunt.tick();
            hunt.stop();
            hunt.stop();
            helper.assertTrue(fox.getTarget()==replacement,"cleanup preserves the new target");
        } finally {hare.discard();}
        helper.succeed();
    }

    @GameTest
    public void snowLeopardSparesNewlyNamedPrey(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,3,3));
        var cat=SnowLeopardContent.SNOW_LEOPARD.create(level,EntitySpawnReason.COMMAND);
        cat.snapTo(Vec3.atBottomCenterOf(at));
        PredatorChecks.hungry(cat);
        var rabbit=EntityTypes.RABBIT.create(level,EntitySpawnReason.NATURAL);
        rabbit.snapTo(Vec3.atBottomCenterOf(at.east()));
        helper.assertTrue(level.addFreshEntity(rabbit),"wild rabbit");
        try {
            var hunt=new SnowLeopardHunt(cat);
            helper.assertTrue(hunt.canUse()&&hunt.quarry()==rabbit,"hungry cat chose rabbit");
            hunt.start();
            for(int i=0;i<11;i++)hunt.tick();
            float health=rabbit.getHealth();
            rabbit.setCustomName(Component.literal("Clover"));
            hunt.tick();
            helper.assertTrue(rabbit.getHealth()==health,"tag stops the pending bite");
            helper.assertFalse(hunt.canContinueToUse(),"no pursuit of named prey");
            hunt.stop();
            rabbit.setCustomName(null);
            hunt=new SnowLeopardHunt(cat);
            helper.assertTrue(hunt.canUse(),"rabbit is wild again");
            hunt.start();
            for(int i=0;i<12;i++)hunt.tick();
            helper.assertTrue(rabbit.getHealth()<health,"wild prey still bitten");
            hunt.stop();
        } finally {rabbit.discard();}
        helper.succeed();
    }

    private static HermitCrab beginSwap(GameTestHelper helper,BlockPos at) {
        var level=helper.getLevel();
        var crab=ShoreLife.HERMIT_CRAB.create(level,EntitySpawnReason.COMMAND);
        var data=new CompoundTag();
        data.putInt("Body",2);
        crab.readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data));
        crab.snapTo(Vec3.atBottomCenterOf(at));
        crab.getGoalSelector().removeAllGoals(goal->true); // Keep the crab at the shell during the swap.
        for(int i=0;i<HermitCrab.REACH_TICKS+2;i++)crab.aiStep();
        helper.assertTrue(crab.working()==HermitCrab.Work.SWAP,"crab began changing shells");
        return crab;
    }

    @GameTest
    public void hermitCrabNeedsTheShellAtTheEndOfTheSwap(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,3,3));
        level.setBlockAndUpdate(at.below(),Blocks.SAND.defaultBlockState());
        for(boolean removed:new boolean[]{true,false}) {
            var shells=new ItemEntity(level,at.getX()+.5,at.getY(),at.getZ()+.5,new ItemStack(SeaOtterContent.SEA_SHELL,2));
            helper.assertTrue(level.addFreshEntity(shells),"dropped two shells");
            try {
                var crab=beginSwap(helper,at);
                if(removed)shells.discard();
                for(int i=0;i<HermitCrab.SWAP_TICKS;i++)crab.aiStep();
                helper.assertTrue(crab.working()==HermitCrab.Work.WANDER,"swap ended");
                if(removed) {
                    helper.assertTrue(crab.shell()==1&&level.isEmptyBlock(at),"missing shell leaves the old shell on the crab");
                } else {
                    helper.assertTrue(crab.shell()==2&&shells.getItem().getCount()==1,"one shell taken");
                    helper.assertTrue(level.getBlockState(at).is(SeaOtterContent.SEA_SHELLS),"old shell laid down");
                }
            } finally {
                if(!shells.isRemoved())shells.discard();
            }
        }
        helper.succeed();
    }

    @GameTest public void dyingCrabCannotTakeAShell(GameTestHelper helper) {interruptSwap(helper,"death");}
    @GameTest public void hermitCrabRespectsALatePickupDelay(GameTestHelper helper) {interruptSwap(helper,"delay");}
    @GameTest public void hermitCrabLeavesANamedReplacement(GameTestHelper helper) {interruptSwap(helper,"name");}
    @GameTest public void hermitCrabRechecksMobGriefing(GameTestHelper helper) {interruptSwap(helper,"rule");}

    private static void interruptSwap(GameTestHelper helper,String change) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,18,3));
        var floor=level.getBlockState(at.below());
        var saved=level.getBlockState(at);
        var flag=net.minecraft.world.level.gamerules.GameRules.MOB_GRIEFING;
        var rules=level.getGameRules();
        boolean previous=rules.get(flag);
        var shells=new ItemEntity(level,at.getX()+.5,at.getY(),at.getZ()+.5,new ItemStack(SeaOtterContent.SEA_SHELL,2));
        try {
            rules.set(flag,true,level.getServer());
            level.setBlockAndUpdate(at.below(),Blocks.SAND.defaultBlockState());
            helper.assertTrue(level.addFreshEntity(shells),"shells offered");
            var crab=beginSwap(helper,at);
            for(int i=1;i<HermitCrab.SWAP_TICKS;i++) crab.aiStep();
            switch(change) {
                case "death" -> crab.setHealth(0);
                case "delay" -> shells.setNeverPickUp();
                case "name" -> {
                    var replacement=shells.getItem().copy();
                    replacement.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,Component.literal("Keepsake"));
                    shells.setItem(replacement);
                }
                case "rule" -> rules.set(flag,false,level.getServer());
                default -> throw new IllegalArgumentException(change);
            }
            crab.aiStep();
            helper.assertTrue(crab.shell()==1&&level.getBlockState(at)==saved,"old shell retained");
            helper.assertTrue(shells.isAlive()&&shells.getItem().getCount()==2,"no item consumed after "+change);
        } finally {
            rules.set(flag,previous,level.getServer());
            shells.discard();
            level.setBlockAndUpdate(at,saved);
            level.setBlockAndUpdate(at.below(),floor);
        }
        helper.succeed();
    }

    @GameTest
    public void hermitCrabLeavesADepletedShellBedAlone(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,3,3));
        var bed=at.east();
        level.setBlockAndUpdate(at.below(),Blocks.SAND.defaultBlockState());
        level.setBlockAndUpdate(bed.below(),Blocks.SAND.defaultBlockState());
        var pair=SeaShellsBlock.laid(2,false,level.getRandom());
        level.setBlockAndUpdate(bed,pair);
        var crab=beginSwap(helper,at);
        var lastShell=SeaShellsBlock.laid(1,false,level.getRandom());
        level.setBlockAndUpdate(bed,lastShell);
        for(int i=0;i<HermitCrab.SWAP_TICKS;i++)crab.aiStep();
        helper.assertTrue(crab.shell()==1&&level.isEmptyBlock(at),"kept the old shell");
        helper.assertTrue(level.getBlockState(bed)==lastShell,"left the smaller shell in place");
        level.setBlockAndUpdate(bed,pair);
        crab=beginSwap(helper,at);
        for(int i=0;i<HermitCrab.SWAP_TICKS;i++)crab.aiStep();
        helper.assertTrue(crab.shell()==2&&level.getBlockState(bed).getValue(SeaShellsBlock.SHELLS)==1,
                "a full bed supplies exactly one shell");
        helper.succeed();
    }

    @GameTest
    public void leafcuttersLoseTheirSharedLeafBetweenGoalChecks(GameTestHelper helper) {
        var level=helper.getLevel();
        var home=helper.absolutePos(new BlockPos(1,3,3));
        var leaf=home.east(4);
        for(int i=0;i<=4;i++)level.setBlockAndUpdate(home.east(i).below(),Blocks.DIRT.defaultBlockState());
        level.setBlockAndUpdate(leaf,Blocks.OAK_LEAVES.defaultBlockState());

        var cutter=LeafcutterContent.TYPE.create(level,EntitySpawnReason.NATURAL);
        var scout=LeafcutterContent.TYPE.create(level,EntitySpawnReason.NATURAL);
        var carrier=LeafcutterContent.TYPE.create(level,EntitySpawnReason.NATURAL);
        SpawnGroupData group=null;
        for(var ant:new Leafcutter[]{cutter,scout,carrier}) {
            ant.snapTo(Vec3.atBottomCenterOf(home));
            group=ant.finalizeSpawn(level,level.getCurrentDifficultyAt(home),EntitySpawnReason.NATURAL,group);
            ant.tickCount=40;
            ant.setOnGround(true);
        }
        for(var ant:new Leafcutter[]{cutter,carrier}) {
            ant.getGoalSelector().tick();
            ant.snapTo(Vec3.atBottomCenterOf(leaf.west()));
            for(int i=0;i<11;i++)ant.getGoalSelector().tick();
        }
        helper.assertTrue(cutter.task()==Leafcutter.CUT,"one tick left to cut");
        carrier.getGoalSelector().tick();
        helper.assertTrue(carrier.laden(),"the other ant has finished cutting");

        level.removeBlock(leaf,false);
        scout.getGoalSelector().tick(); // Clears the shared target while the next scan is on cooldown.
        cutter.getGoalSelector().tickRunningGoals(false);
        helper.assertFalse(cutter.laden(),"no load from a missing leaf");
        cutter.getGoalSelector().tick();
        helper.assertTrue(cutter.task()==Leafcutter.SEARCH&&cutter.deliveries()==0,"abandoned the cut");
        carrier.snapTo(Vec3.atBottomCenterOf(home));
        for(int i=0;i<9;i++)carrier.getGoalSelector().tick();
        helper.assertTrue(cutter.deliveries()==1,"the colony still receives the finished load");
        helper.succeed();
    }

    @GameTest
    public void everyDietCanRaiseYoung(GameTestHelper helper) {
        var level=helper.getLevel();
        var player=helper.makeMockPlayer(GameType.SURVIVAL);
        player.setShiftKeyDown(true);
        var pos=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(4,16,4)));
        player.setPos(pos);
        int pairs=0, groups=0;
        helper.assertTrue(WildlifeDiet.species().size()==212,"all animal diets");
        for(String id:new TreeSet<>(WildlifeDiet.species())) {
            var type=BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.fromNamespaceAndPath("realistic_worldgen",id)).orElseThrow();
            var food=WildlifeDiet.foods(id).getFirst();
            for(var item:WildlifeDiet.foods(id))
                helper.assertTrue(!new ItemStack(item).isEmpty(),id+" has real food items");
            // Bears have their own tests and ants use a colony and a second bare clearing.
            if(id.equals("brown_bear")||id.equals("black_bear")||id.equals("harvester_ant")) continue;
            var first=type.create(level,EntitySpawnReason.COMMAND);
            var second=type.create(level,EntitySpawnReason.COMMAND);
            for(var e:new Entity[]{first,second}) {
                e.snapTo(pos);
                if(e instanceof TamableAnimal pet) pet.tame(player);
                if(e instanceof AgeableMob age) age.setAge(0);
                if(e instanceof BirdFlock f) f.setCount(BirdFlock.COUNT_MIN);
                if(e instanceof SwarmEntity s) s.setCount(1);
                player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(food,2));
                helper.assertTrue(WildlifeCourtship.offer(player,InteractionHand.MAIN_HAND,e).consumesAction(),id+" accepts its food");
                helper.assertTrue(player.getMainHandItem().getCount()==1,id+" uses one item");
                WildlifeCourtship.offer(player,InteractionHand.MAIN_HAND,e);
                helper.assertTrue(player.getMainHandItem().getCount()==1,id+" does not eat twice");
            }
            if(first instanceof BirdFlock f) {
                helper.assertTrue(f.count()==BirdFlock.COUNT_MIN+1,id+" flock grows");
                groups++;
            } else if(first instanceof SwarmEntity s) {
                helper.assertTrue(s.count()==2,id+" swarm grows");
                groups++;
            } else {
                if(second instanceof Hedgehog pet) {
                    var other=helper.makeMockPlayer(GameType.SURVIVAL);
                    other.setUUID(java.util.UUID.randomUUID());
                    other.setShiftKeyDown(true);
                    other.setPos(pos);
                    pet.tame(other);
                    helper.assertFalse(WildlifeCourtship.seeking(pet,level.getGameTime()),"feeding cannot transfer owners");
                    other.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(food,2));
                    WildlifeCourtship.offer(other,InteractionHand.MAIN_HAND,pet);
                    helper.assertTrue(WildlifeCourtship.seeking(pet,level.getGameTime()),"new owner can feed");
                    helper.assertFalse(WildlifeCourtship.birth(level,first,pet),"different offline owners cannot pair");
                    pet.tame(player);
                    player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(food,2));
                    WildlifeCourtship.offer(player,InteractionHand.MAIN_HAND,pet);
                    helper.assertTrue(player.getMainHandItem().getCount()==1,"original owner feeds afresh");
                }
                helper.assertTrue(WildlifeCourtship.birth(level,first,second),id+" can produce young");
                var children=level.getEntitiesOfClass(Entity.class,new AABB(pos,pos).inflate(2),e->e.getType()==type);
                helper.assertTrue(children.size()==1,id+" one newborn");
                var child=children.getFirst();
                if(child instanceof org.realisticworldgen.fabric.Whale calf) {
                    helper.assertTrue(first.getUUID().equals(calf.parent()),"whale remembers its birth parent");
                    helper.assertFalse(calf.isPassenger(),"the calf swims independently");
                }
                if(child instanceof TamableAnimal newborn)
                    helper.assertTrue(newborn.isTame()&&newborn.isOwnedBy(player),id+" inherits the shared owner");
                if(child instanceof AgeableMob young) helper.assertTrue(young.isBaby(),id+" born young");
                else if(child instanceof LivingEntity young)
                    helper.assertTrue(young.getAttributeValue(Attributes.SCALE)<1,id+" newborn scale");
                helper.assertFalse(WildlifeCourtship.birth(level,first,second),id+" no second litter");
                helper.assertFalse(WildlifeCourtship.seeking(child,level.getGameTime()),id+" newborn cannot breed");
                child.discard();
                pairs++;
            }
            first.discard();
            second.discard();
        }
        System.out.println("WILDLIFE_FAMILIES pairs="+pairs+" groups="+groups);
        helper.succeed();
    }
    @GameTest
    public void showersBringCollectibleWorms(GameTestHelper helper) {
        var level=helper.getLevel();
        var id=java.util.UUID.randomUUID();
        var at=helper.absolutePos(new BlockPos(4,42,4));
        var rules=level.getGameRules();
        var flag=net.minecraft.world.level.gamerules.GameRules.SPAWN_MOBS;
        boolean before=rules.get(flag);
        float rain=level.getRainLevel(1F);
        var boxes=new AABB(at).inflate(24,12,24);
        // GameTest may choose a desert or snowy biome. Use a genuine rainy plains column.
        var plains=level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BIOME)
                .getOrThrow(net.minecraft.world.level.biome.Biomes.PLAINS);
        var restore=new java.util.ArrayList<Runnable>();
        try {
            for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++) {
                var chunk=level.getChunk((at.getX()>>4)+x,(at.getZ()>>4)+z);
                for(int y=chunk.getSectionIndex(at.getY()-6);y<=chunk.getSectionIndex(at.getY()+10);y++) {
                    var section=chunk.getSection(y);
                    var original=section.copy();
                    restore.add(()->section.fillBiome(original::getBiome,0,0,0));
                    section.fillBiome((a,b,c)->plains,0,0,0);
                }
            }
            level.environmentAttributes().invalidateTickCache();
            for(int x=-12;x<=12;x++) for(int z=-12;z<=12;z++)
                level.setBlockAndUpdate(at.offset(x,-1,z),net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState());
            level.setBlockAndUpdate(at.above(3),net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultBlockState());
            level.setRainLevel(1);
            WormRain.observe(level,id,at);
            level.setRainLevel(0);
            helper.assertTrue(WormRain.natural(level,at.east(4)),"an indoor player still sees worms after rain");
            helper.assertFalse(WormRain.natural(level,at),"no worm under the roof");
            var shower=new WormRain.Shower(at,level.getGameTime()-20);
            helper.assertFalse(shower.damp(at,shower.time()+1200),"wet window closes");
            helper.assertFalse(shower.damp(at.east(60),level.getGameTime()),"cannot take rain through a teleport");
            rules.set(flag,false,level.getServer());
            helper.assertTrue(WormRain.surface(level,at,shower)==0,"mob spawning off");
            rules.set(flag,true,level.getServer());
            int spawned=0;
            for(int pass=0;pass<5;pass++) {
                spawned+=WormRain.surface(level,at,shower);
                var visible=level.getEntitiesOfClass(Earthworm.class,boxes);
                helper.assertTrue(spawned==visible.size()&&spawned<=WormRain.LOCAL_LIMIT,
                        "Every surfaced worm must be visible to the next count, added "+spawned+" visible "+visible.size());
                helper.assertTrue(visible.stream().allMatch(w->level.isPositionEntityTicking(w.blockPosition())),
                        "All worms must be in ticking terrain");
            }
            var worms=level.getEntitiesOfClass(Earthworm.class,boxes);
            helper.assertTrue(worms.size()==WormRain.LOCAL_LIMIT,"small shared local cap");
            var player=helper.makeMockPlayer(GameType.SURVIVAL);
            var worm=worms.getFirst();
            helper.assertTrue(worm.interact(player,InteractionHand.MAIN_HAND,Vec3.ZERO).consumesAction(),"hand pickup");
            helper.assertTrue(worm.isRemoved()&&player.getInventory().countItem(SmallFaunaContent.EARTHWORM_ITEM)==1,"one collectible worm");
            helper.assertFalse(worm.interact(player,InteractionHand.MAIN_HAND,Vec3.ZERO).consumesAction(),"no duplicate pickup");
            helper.succeed();
        } finally {
            for(var e:level.getEntitiesOfClass(Earthworm.class,boxes)) e.discard();
            for(int x=-12;x<=12;x++) for(int z=-12;z<=12;z++) level.removeBlock(at.offset(x,-1,z),false);
            level.removeBlock(at.above(3),false);
            rules.set(flag,before,level.getServer());
            level.setRainLevel(rain);
            WormRain.forget(id);
            restore.forEach(Runnable::run);
            level.environmentAttributes().invalidateTickCache();
        }
    }
    @GameTest(maxTicks=80)
    public void realFoodCallbackBringsASettFamily(GameTestHelper helper) {
        var level=helper.getLevel();
        var player=helper.makeMockPlayer(GameType.SURVIVAL);
        var at=helper.absolutePos(new BlockPos(2,3,2));
        var box=new AABB(at).inflate(4);
        var main=InteractionHand.MAIN_HAND;
        player.setShiftKeyDown(true);
        player.setItemInHand(main,new ItemStack(net.minecraft.world.item.Items.SWEET_BERRIES,2));
        player.snapTo(Vec3.atBottomCenterOf(at.south()));
        for(int i=0;i<=1;i++) {
            var pos=at.east(i);
            level.setBlockAndUpdate(pos.below(),net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState());
            var adult=BadgerContent.BADGER.create(level,EntitySpawnReason.COMMAND);
            adult.snapTo(Vec3.atBottomCenterOf(pos));
            adult.setNoAi(true);
            level.addFreshEntity(adult);
            helper.assertTrue(net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.invoker()
                    .interact(player,level,main,adult,new net.minecraft.world.phys.EntityHitResult(adult))
                    .consumesAction(),"normal player interaction succeeds");
        }
        helper.assertTrue(player.getMainHandItem().isEmpty(),"one berry per parent");
        helper.runAfterDelay(56,()->{
            var family=level.getEntitiesOfClass(Badger.class,box);
            helper.assertTrue(family.size()==3&&family.stream().filter(Badger::isBaby).count()==1,"two adults and one cub");
            family.forEach(Entity::discard);
            helper.succeed();
        });
    }

    @GameTest
    public void antColoniesNeedAnotherBarePatch(GameTestHelper helper) {
        var level=helper.getLevel();
        var player=helper.makeMockPlayer(GameType.SURVIVAL);
        var at=helper.absolutePos(new BlockPos(4,26,4));
        var main=InteractionHand.MAIN_HAND;
        try {
            player.setShiftKeyDown(true);
            player.setItemInHand(main,new ItemStack(net.minecraft.world.item.Items.WHEAT_SEEDS,2));
            for(int x=-7;x<=7;x++) for(int z=-3;z<=3;z++)
                level.setBlockAndUpdate(at.offset(x,-1,z),net.minecraft.world.level.block.Blocks.COARSE_DIRT.defaultBlockState());
            var trail=new AntTrail(AntContent.TRAIL,level);
            helper.assertTrue(trail.placeAt(level,at.west(3))&&level.addFreshEntity(trail),"first ant colony");
            var ground=at.east(3).below();
            player.snapTo(Vec3.atBottomCenterOf(ground.above().south()));
            var hit=new net.minecraft.world.phys.BlockHitResult(Vec3.atBottomCenterOf(ground.above()),net.minecraft.core.Direction.UP,ground,false);
            net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker().interact(player,level,main,hit);
            helper.assertTrue(player.getMainHandItem().getCount()==1,"one seed");
            helper.assertTrue(level.getEntitiesOfClass(AntTrail.class,new AABB(at).inflate(9)).size()==2,"two ant colonies");
            helper.succeed();
        } finally {
            for(var e:level.getEntitiesOfClass(AntTrail.class,new AABB(at).inflate(9))) e.discard();
            for(int x=-7;x<=7;x++) for(int z=-3;z<=3;z++) level.removeBlock(at.offset(x,-1,z),false);
        }
    }
}
