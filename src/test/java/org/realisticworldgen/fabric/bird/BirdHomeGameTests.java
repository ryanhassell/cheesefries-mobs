package org.realisticworldgen.fabric.bird;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.WoodlandLife;
import org.realisticworldgen.fabric.Woodpecker;
import org.realisticworldgen.fabric.fauna.CanaryContent;
import org.realisticworldgen.fabric.fauna.FaunaTwoContent;
import org.realisticworldgen.fabric.fauna.RobinContent;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock;
import org.realisticworldgen.fabric.fauna.VanillaWildlife;
import org.realisticworldgen.fabric.mob.LandStock;
import org.realisticworldgen.fabric.wood.TreeHollowBlock;

import java.util.UUID;

/** Exercise the real goal after its seasonal gate, with registered blocks and a live mate. */
public final class BirdHomeGameTests {
    private static final BlockPos HOME=new BlockPos(3,3,3);

    private static void hedge(GameTestHelper helper) {
        var leaves=Blocks.OAK_LEAVES.defaultBlockState().setValue(BlockStateProperties.PERSISTENT,true);
        helper.setBlock(HOME.below(),leaves);
        helper.setBlock(HOME.below().west(),leaves);
    }

    @GameTest
    public void incubatingRobinWaitsForUnloadedHome(GameTestHelper helper) {
        var level=helper.getLevel();
        var here=helper.absolutePos(HOME);
        var away=here.east(4096);
        helper.assertTrue(!level.hasChunkAt(away)&&level.getWorldBorder().isWithinBounds(away),"unloaded home fixture");
        var parent=RobinContent.ROBIN.create(level,EntitySpawnReason.NATURAL);
        parent.snapTo(Vec3.atBottomCenterOf(here));
        parent.setNest(away);
        var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        parent.saveWithoutId(out);
        var data=out.buildResult();
        data.putInt("NestPhase",NestingGoal.Phase.SIT.ordinal());
        var loaded=RobinContent.ROBIN.create(level,EntitySpawnReason.LOAD);
        loaded.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data));
        boolean eligible=loaded.nestingPhase().canUse();
        helper.assertTrue(away.equals(loaded.nest()),"incubating parent keeps the clutch address while its chunk is missing");
        helper.assertTrue(!eligible&&!loaded.sitting()&&!level.hasChunkAt(away),"no movement lock or forced load");
        var again=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        loaded.saveWithoutId(again);
        helper.assertTrue(again.buildResult().getIntOr("NestPhase",-1)==NestingGoal.Phase.SIT.ordinal(),"save while waiting");
        helper.succeed();
    }

    @GameTest
    public void reloadedRobinFeedsItsOccupiedNursery(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(HOME);
        hedge(helper);
        helper.setBlock(HOME.above(2),Blocks.OAK_PLANKS.defaultBlockState());
        var cup=BirdContent.BIRD_NEST.defaultBlockState().setValue(BirdNestBlock.SPECIES,BirdEggs.Species.ROBIN);
        var hollow=TreeHollowBlock.of(Blocks.OAK_LOG.defaultBlockState(),Direction.EAST,
                TreeHollowBlock.Held.NEST,BirdEggs.Species.ROBIN);
        for(var bed:java.util.List.of(cup,hollow)) {
            level.setBlockAndUpdate(at,bed);
            var chick=RobinContent.ROBIN.create(level,EntitySpawnReason.BREEDING);
            chick.setAge(EggClock.CHICK_AGE);
            chick.snapTo(Brood.pinAt(level,at,0).point());
            helper.assertTrue(level.addFreshEntity(chick),"chick in nursery");
            var parent=RobinContent.ROBIN.create(level,EntitySpawnReason.LOAD);
            try {
                parent.snapTo(bed==cup?Vec3.atBottomCenterOf(at)
                        :Vec3.atBottomCenterOf(at.east()).add(-.18,TreeHollowBlock.floor(bed),0));
                parent.setNest(at);
                var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
                parent.saveWithoutId(out);
                var data=out.buildResult();
                // Older saves carry the phase, home and food but no feeding counters.
                data.putInt("NestPhase",NestingGoal.Phase.BROOD.ordinal());
                data.putBoolean("Carry",true);
                var back=RobinContent.ROBIN.create(level,EntitySpawnReason.LOAD);
                back.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),data));
                var goal=back.nestingPhase();
                helper.assertTrue(goal.canUse(),"own hatchling does not displace its parent");
                goal.start();
                goal.tick();
                helper.assertTrue(goal.phase()==NestingGoal.Phase.BROOD&&at.equals(back.nest())
                        &&!back.carryingFood()&&chick.getAge()>EggClock.CHICK_AGE,"fed the resident chick");
                var saved=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
                back.saveWithoutId(saved);
                var continued=saved.buildResult();
                helper.assertTrue(continued.getIntOr("NestBroodTicks",0)==NestingGoal.SIT_BEAT
                        &&continued.getIntOr("NestBroodBeat",0)==NestingGoal.SIT_BEAT,"preserve the next feeding interval");
                helper.assertTrue(level.getBlockState(at)==bed&&!NestClaims.claim(level,at,UUID.randomUUID(),null),
                        "kept one occupied bed without laying another egg");
            } finally {
                NestClaims.release(level,at,parent.getUUID(),null);
                chick.discard();
            }
        }
        helper.succeed();
    }

    @GameTest
    public void reloadedRobinDoesNotRefillAnIncubatingClutch(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(HOME);
        hedge(helper);
        var cup=BirdContent.BIRD_NEST.defaultBlockState().setValue(BirdNestBlock.SPECIES,BirdEggs.Species.ROBIN)
                .setValue(BirdNestBlock.EGGS,4).setValue(BirdNestBlock.HATCH,EggClock.VERY_CRACKED);
        var hollow=TreeHollowBlock.of(Blocks.OAK_LOG.defaultBlockState(),Direction.EAST,
                TreeHollowBlock.Held.NEST_EGGS_4_HATCHING,BirdEggs.Species.ROBIN);
        var mate=RobinContent.ROBIN.create(level,EntitySpawnReason.NATURAL);
        mate.snapTo(Vec3.atBottomCenterOf(at.east(2)));
        helper.assertTrue(level.addFreshEntity(mate),"mate loaded");
        try {
            for(var full:java.util.List.of(cup,hollow)) {
                var parent=RobinContent.ROBIN.create(level,EntitySpawnReason.NATURAL);
                parent.setMate(mate.getUUID());
                mate.setMate(parent.getUUID());
                parent.snapTo(full==cup?Vec3.atBottomCenterOf(at)
                        :Vec3.atBottomCenterOf(at.east()).add(-.18,TreeHollowBlock.floor(full),0));
                try {
                    level.setBlockAndUpdate(at,full);
                    parent.setNest(at);
                    var goal=parent.nestingPhase();
                    goal.start();
                    for(int i=0;i<NestingGoal.LOOK_EVERY/4+2;i++) goal.tick();
                    helper.assertTrue(goal.phase()==NestingGoal.Phase.SIT&&parent.sitting(),"incubating before save");
                    var left=Nests.withEggs(full,3); // A player takes one egg without crouching.
                    level.setBlockAndUpdate(at,left);
                    NestLedger.touch(level,at);
                    var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
                    parent.saveWithoutId(out);
                    var loaded=RobinContent.ROBIN.create(level,EntitySpawnReason.LOAD);
                    loaded.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),out.buildResult()));
                    var resumed=loaded.nestingPhase();
                    helper.assertTrue(resumed.canUse(),"remembered clutch eligible");
                    resumed.start();
                    for(int i=0;i<NestingGoal.LOOK_EVERY/4+2;i++) resumed.tick();
                    helper.assertTrue(level.getBlockState(at)==left,"reload preserves the three cracked eggs in "+full);
                    helper.assertTrue(resumed.phase()==NestingGoal.Phase.SIT&&loaded.sitting(),"parent resumed incubation");
                } finally {
                    NestClaims.release(level,at,parent.getUUID(),mate.getUUID());
                    NestLedger.of(level).remove(at);
                }
            }
        } finally {
            mate.discard();
        }
        helper.succeed();
    }

    @GameTest
    public void naturalCanaryKeepsLeafForkEligibilityAfterSpawnFinalization(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(HOME);
        hedge(helper);
        var natural=CanaryContent.CANARY.create(level,EntitySpawnReason.NATURAL);
        var visitor=CanaryContent.CANARY.create(level,EntitySpawnReason.NATURAL);
        // The custom stock marks its bird before finalizing with the same spawn reason.
        SmallFaunaStock.prepare(visitor,at.getX()+.5,at.getY(),at.getZ()+.5,0);
        for(var bird:java.util.List.of(natural,visitor)) {
            bird.snapTo(Vec3.atBottomCenterOf(at));
            bird.finalizeSpawn(level,level.getCurrentDifficultyAt(at),EntitySpawnReason.NATURAL,null);
        }
        VanillaWildlife.prepare(natural,level);
        helper.assertTrue(visitor.stocked()&&LandStock.stocked(visitor),"temporary stock stays tagged");
        helper.assertTrue(at.equals(BirdHomes.find(level,at,BirdEggs.Species.CANARY,natural.getUUID(),
                null,at::equals,true)),"persistent hedge has a valid canary fork without an offered cup");
        helper.assertFalse(natural.stocked(),"natural spawner did not use custom stock");
        helper.assertFalse(LandStock.stocked(natural),"a stock tag would block fresh cups for native canaries");
        helper.succeed();
    }

    @GameTest
    public void temporaryCanariesAdoptAnEmptyCupAndLeaveTheHedgeIntact(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(HOME);
        hedge(helper);
        var leaves=level.getBlockState(at.below());
        helper.setBlock(HOME,BirdContent.BIRD_NEST.defaultBlockState());
        var a=CanaryContent.CANARY.create(level,EntitySpawnReason.NATURAL);
        var b=CanaryContent.CANARY.create(level,EntitySpawnReason.NATURAL);
        a.setStocked(true);b.setStocked(true);
        a.setMate(b.getUUID());b.setMate(a.getUUID());
        a.snapTo(Vec3.atBottomCenterOf(at));
        b.snapTo(Vec3.atBottomCenterOf(at.west()));
        helper.assertTrue(level.addFreshEntity(a)&&level.addFreshEntity(b),"pair loaded");
        var goal=a.nestingPhase();
        try {
            helper.assertTrue(goal!=null,"cup adoption is registered");
            goal.start();
            goal.tick();
            helper.assertTrue(at.equals(a.nest())&&goal.phase()==NestingGoal.Phase.LAY,"empty default cup adopted");
            helper.assertTrue(NestLedger.of(level).get(at,level.getGameTime()).planned(),"reused cup counts against cap");
            helper.assertFalse(NestClaims.claim(level,at,UUID.randomUUID(),null),"second pair rejected");
            for(int i=0;i<NestingGoal.LOOK_EVERY/4;i++) goal.tick();
            var state=level.getBlockState(at);
            helper.assertTrue(Nests.eggs(state)==1&&Nests.speciesOf(state)==BirdEggs.Species.CANARY,"egg names its actual layer");
            helper.assertTrue(level.getBlockState(at.below())==leaves,"persistent support untouched");
            helper.assertFalse(NestLedger.of(level).get(at,level.getGameTime()).planned(),"plan became an active clutch");
            helper.assertFalse(BirdHomes.available(state,BirdEggs.Species.ROBIN),"other species cannot adopt");
        } finally {
            NestClaims.release(level,at,a.getUUID(),b.getUUID());
            NestLedger.of(level).remove(at);
            a.discard();b.discard();
        }
        helper.succeed();
    }

    @GameTest
    public void hummingbirdChickRechecksARepurposedHollowAfterHatchingAndReload(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(HOME);
        var bed=TreeHollowBlock.of(Blocks.OAK_LOG.defaultBlockState(),Direction.EAST,
                TreeHollowBlock.Held.NEST,BirdEggs.Species.HUMMINGBIRD);
        var chick=FaunaTwoContent.HUMMINGBIRD.create(level,EntitySpawnReason.BREEDING);
        chick.setAge(EggClock.CHICK_AGE);
        chick.snapTo(LevelClock.hollowChickSpot(at,bed,0,chick.getRandom()));
        helper.setBlock(HOME,bed);
        var goal=chick.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                .filter(Brood.NestlingGoal.class::isInstance).findFirst().orElseThrow();
        helper.assertTrue(goal.canUse(),"post-hatch woven lining retains its chick without a parent");
        goal.start();
        goal.tick();
        helper.assertTrue(chick.pinPoint()!=null,"hatchling held at the mouth");
        var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        chick.saveWithoutId(out);

        // A single player sapling also uses HUMMINGBIRD in the species property.
        var stored=bed.setValue(TreeHollowBlock.HELD,TreeHollowBlock.Held.NUTS);
        helper.setBlock(HOME,stored);
        var motion=new Vec3(.03,0,0);
        chick.setDeltaMovement(motion);
        goal.tick();
        helper.assertTrue(chick.pinPoint()==null&&motion.equals(chick.getDeltaMovement()),"storage releases the chick immediately");
        var back=FaunaTwoContent.HUMMINGBIRD.create(level,EntitySpawnReason.LOAD);
        back.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),out.buildResult()));
        helper.assertTrue(back.getAge()==EggClock.CHICK_AGE&&back.getUUID().equals(chick.getUUID()),"same saved chick");
        helper.assertFalse(new Brood.NestlingGoal(back).canUse(),"no new pin in player storage after reload");
        helper.assertTrue(level.getBlockState(at)==stored,"deposit untouched");
        helper.setBlock(HOME,bed.setValue(TreeHollowBlock.HELD,TreeHollowBlock.Held.NEST_EGGS_1)
                .setValue(TreeHollowBlock.SPECIES,BirdEggs.Species.ROBIN));
        helper.assertFalse(new Brood.NestlingGoal(back).canUse(),"a replacement clutch belongs to its own species");
        helper.setBlock(HOME,bed);
        helper.assertTrue(new Brood.NestlingGoal(back).canUse(),"a surviving bed still works after reload");
        back.snapTo(Vec3.atBottomCenterOf(at.above()));
        helper.assertFalse(new Brood.NestlingGoal(back).canUse(),"never pull a chick down through the roof");
        helper.succeed();
    }

    @GameTest
    public void birdLeavesAPlayerDepositBetweenClaimAndLining(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(HOME);
        var state=TreeHollowBlock.of(Blocks.OAK_LOG.defaultBlockState(),Direction.EAST,TreeHollowBlock.Held.EMPTY);
        level.setBlockAndUpdate(at,state);
        var robin=RobinContent.ROBIN.create(level,EntitySpawnReason.NATURAL);
        var mate=RobinContent.ROBIN.create(level,EntitySpawnReason.NATURAL);
        robin.setStocked(true);robin.setMate(mate.getUUID());mate.setMate(robin.getUUID());
        robin.snapTo(Vec3.atBottomCenterOf(at.east()).add(0,TreeHollowBlock.floor(state),0));
        mate.snapTo(Vec3.atBottomCenterOf(at.east(2)));
        helper.assertTrue(level.addFreshEntity(mate),"mate loaded");
        var goal=robin.nestingPhase();
        try {
            robin.setNest(at);
            goal.start();goal.tick();
            helper.assertTrue(goal.phase()==NestingGoal.Phase.BUILD,"empty cavity needs lining");
            var deposit=state.setValue(TreeHollowBlock.HELD,TreeHollowBlock.Held.NUTS);
            level.setBlockAndUpdate(at,deposit);
            for(int i=0;i<=NestingGoal.LOOK_EVERY/4;i++) goal.tick();
            helper.assertTrue(level.getBlockState(at)==deposit,"player deposit is unchanged");
            helper.assertTrue(robin.nest()==null&&!NestClaims.claimed(level,at),"replaced cavity released");
        } finally {
            NestClaims.release(level,at,robin.getUUID(),mate.getUUID());
            NestLedger.of(level).remove(at);
            mate.discard();
        }
        helper.succeed();
    }

    @GameTest
    public void reloadedWoodpeckerLeavesAnEmptiedHollow(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(HOME);
        var original=level.getBlockState(at);
        var full=TreeHollowBlock.of(Blocks.OAK_LOG.defaultBlockState(),Direction.EAST,TreeHollowBlock.Held.EGGS_4);
        var bird=WoodlandLife.WOODPECKER.create(level,EntitySpawnReason.LOAD);
        try {
            level.setBlockAndUpdate(at,full);
            var parent=WoodlandLife.WOODPECKER.create(level,EntitySpawnReason.NATURAL);
            parent.snapTo(Vec3.atBottomCenterOf(at).add(.2,TreeHollowBlock.floor(full),0));
            parent.setNest(at);
            parent.setSitting(true);
            var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
            parent.saveWithoutId(out);
            bird.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),out.buildResult()));
            var goal=bird.nestingPhase();
            goal.start();
            goal.tick();
            helper.assertTrue(goal.phase()==NestingGoal.Phase.LAY&&NestClaims.claimed(level,at),"saved clutch resumed");
            // A crouching player takes all the eggs before sitting resumes. No mate to lay again.
            var chips=full.setValue(TreeHollowBlock.HELD,full.getValue(TreeHollowBlock.HELD).withEggs(0));
            level.setBlockAndUpdate(at,chips);
            NestLedger.touch(level,at);
            for(int i=0;i<NestingGoal.LOOK_EVERY/4;i++) goal.tick();
            helper.assertTrue(bird.nest()==null&&!NestClaims.claimed(level,at),"nest and claim released");
            var next=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
            bird.saveWithoutId(next);
            helper.assertTrue(!bird.sitting()&&bird.working()==Woodpecker.Work.CLING&&!next.buildResult().contains("HoleY"),
                    "adult returns to bark without saving an occupied hole");
            helper.assertTrue(level.getBlockState(at)==chips,"empty lining retained");
        } finally {
            NestClaims.release(level,at,bird.getUUID(),null);
            NestLedger.of(level).remove(at);
            level.setBlockAndUpdate(at,original);
        }
        helper.succeed();
    }

    @GameTest
    public void failedApproachReleasesClaimAndTriesTheOtherCup(GameTestHelper helper) {
        var level=helper.getLevel();
        var first=helper.absolutePos(HOME);
        var second=first.west();
        hedge(helper);
        level.setBlockAndUpdate(first,BirdContent.BIRD_NEST.defaultBlockState());
        level.setBlockAndUpdate(second.below(),level.getBlockState(first.below()));
        level.setBlockAndUpdate(second,BirdContent.BIRD_NEST.defaultBlockState());
        var bird=CanaryContent.CANARY.create(level,EntitySpawnReason.NATURAL);
        var mate=CanaryContent.CANARY.create(level,EntitySpawnReason.NATURAL);
        bird.setStocked(true);mate.setStocked(true);
        bird.setMate(mate.getUUID());mate.setMate(bird.getUUID());
        bird.snapTo(Vec3.atBottomCenterOf(first.east()));
        mate.snapTo(Vec3.atBottomCenterOf(second.south()));
        helper.assertTrue(level.addFreshEntity(mate),"mate loaded");
        var goal=bird.nestingPhase();
        try {
            bird.setNest(first);
            goal.start();goal.tick();
            helper.assertTrue(first.equals(bird.nest()),"first cup selected");
            // Freeze movement by advancing the nesting goal alone, as if a window blocked the route.
            for(int i=0;i<300&&goal.phase()!=NestingGoal.Phase.NONE;i++) goal.tick();
            helper.assertTrue(bird.nest()==null&&!NestClaims.claimed(level,first),"unreachable cup released");
            goal.start();goal.tick();
            helper.assertTrue(second.equals(bird.nest()),"other cup tried");
            helper.assertTrue(Nests.eggs(level.getBlockState(first))==0,"nothing laid from a distance");
        } finally {
            for(var at:java.util.List.of(first,second)) {
                NestClaims.release(level,at,bird.getUUID(),mate.getUUID());
                NestLedger.of(level).remove(at);
            }
            mate.discard();
        }
        helper.succeed();
    }

    @GameTest
    public void stalePartnerGetsAGracePeriodThenSurvivorCanCourt(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(HOME);
        var bird=CanaryContent.CANARY.create(level,EntitySpawnReason.NATURAL);
        var mate=CanaryContent.CANARY.create(level,EntitySpawnReason.NATURAL);
        bird.setMate(mate.getUUID());mate.setMate(bird.getUUID());
        bird.setNest(at);
        var goal=bird.nestingPhase();
        goal.checkPair(level,0);
        goal.checkPair(level,NestClaims.TTL-1);
        helper.assertTrue(mate.getUUID().equals(bird.mate()),"unloaded mate preserved");
        goal.checkPair(level,NestClaims.TTL);
        helper.assertTrue(bird.mate()==null&&bird.nest()==null,"missing mate and old site cleared");
        bird.setMate(mate.getUUID());
        mate.snapTo(Vec3.atBottomCenterOf(at));
        helper.assertTrue(level.addFreshEntity(mate),"mate loaded");
        try {
            goal.checkPair(level,NestClaims.TTL+1);
            helper.assertTrue(mate.getUUID().equals(bird.mate()),"living pair unaffected");
            mate.setMate(null);
            goal.checkPair(level,NestClaims.TTL+2);
            helper.assertTrue(bird.mate()==null,"a broken bond need not wait for an absent mate");
        } finally {mate.discard();}
        helper.succeed();
    }

    @GameTest
    public void shelterNeedsAnEntranceAndAirForANewCup(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(HOME);
        hedge(helper);
        helper.setBlock(HOME.above(2),Blocks.OAK_PLANKS);
        helper.assertTrue(BirdHomes.fork(level,at),"side opening beneath a roof");
        var bird=UUID.randomUUID();
        helper.assertTrue(at.equals(BirdHomes.find(level,at,BirdEggs.Species.ROBIN,bird,null,at::equals,true)),
                "a resident selects a persistent leaf fork");
        helper.assertTrue(BirdHomes.find(level,at,BirdEggs.Species.ROBIN,bird,null,at::equals,false)==null,
                "a temporary visitor does not build in unoffered air");
        helper.setBlock(HOME,Blocks.LANTERN);
        helper.assertFalse(BirdHomes.fork(level,at),"decor is never replaced");
        helper.setBlock(HOME,Blocks.AIR);
        for(var d:Direction.Plane.HORIZONTAL) helper.setBlock(HOME.relative(d),Blocks.GLASS);
        helper.assertFalse(BirdHomes.fork(level,at),"sealed shelf rejected");
        var chick=FaunaTwoContent.HUMMINGBIRD.create(level,EntitySpawnReason.BREEDING);
        chick.setBaby(true);
        chick.snapTo(Vec3.atBottomCenterOf(at));
        helper.assertTrue(level.addFreshEntity(chick),"a hatchling sits in the empty bed");
        try {
            helper.assertFalse(BirdHomes.vacant(level,at,UUID.randomUUID(),null),"chick retains its nursery");
            helper.assertFalse(chick.nestingPhase().canUse(),"a chick cannot start a second nest");
        } finally {chick.discard();}
        helper.succeed();
    }
}
