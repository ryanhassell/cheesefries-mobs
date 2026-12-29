package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.GreatWhales;
import org.realisticworldgen.fabric.mob.OrcaSealChaseGoal;

/** Exercise interruptions in the full suite as well as in the focused scenario runner. */
public class HuntInterruptionGameTests {
    @GameTest public void greySealReleasesAnObstructedDive(GameTestHelper h) {
        var level=h.getLevel();
        var at=h.absolutePos(new BlockPos(2,4,3));
        var target=at.east(2).below(3);
        var pool=BlockPos.betweenClosedStream(at.offset(-1,-3,-1),at.offset(3,1,1)).map(BlockPos::immutable).toList();
        var saved=pool.stream().map(level::getBlockState).toList();
        var seal=GreySealContent.GREY_SEAL.create(level,EntitySpawnReason.COMMAND);
        try {
            for(var p:pool) level.setBlock(p,(p.getY()>at.getY()?Blocks.AIR:Blocks.WATER).defaultBlockState(),18);
            seal.setNoAi(true);
            seal.snapTo(Vec3.atBottomCenterOf(at));
            seal.tick();
            seal.setNoAi(false);
            seal.snapTo(Vec3.atBottomCenterOf(at));
            h.assertTrue(seal.isInWater(),"submerged adult");
            var tag=new CompoundTag();
            var mind=new CompoundTag();
            mind.putFloat("Hunger",1);
            tag.put("Mind",mind);
            seal.mind().load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),tag));
            var dive=seal.goal(GreySeal.DiveGoal.class);
            var move=seal.getMoveControl();
            seal.getRandom().setSeed(1539L); // Two blocks east, three down from the waterline.
            h.assertTrue(dive.canUse(),"open water dive");
            dive.start();
            dive.tick();
            move.tick();
            h.assertTrue(move.hasWanted()&&target.equals(BlockPos.containing(move.getWantedX(),move.getWantedY(),move.getWantedZ()))
                    &&seal.getSpeed()>0,"swimming toward the test cell");
            level.setBlock(target,Blocks.MANGROVE_ROOTS.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED,true),18);
            h.assertFalse(dive.canContinueToUse(),"solid roots block a dive even though they contain water");
            dive.stop();
            move.tick();
            h.assertTrue(!move.hasWanted()&&seal.getSpeed()==0,"the cancelled dive stopped steering");
        } finally {
            seal.discard();
            for(int i=0;i<pool.size();i++) level.setBlock(pool.get(i),saved.get(i),18);
        }
        h.succeed();
    }

    @GameTest public void orcaReleasesOnlyItsOwnIntercept(GameTestHelper h) {
        var level=h.getLevel();
        var at=h.absolutePos(new BlockPos(2,3,3));
        var pool=BlockPos.betweenClosedStream(at.offset(-1,-1,-1),at.offset(4,1,1)).map(BlockPos::immutable).toList();
        var saved=pool.stream().map(level::getBlockState).toList();
        try {
            for(var p:pool) level.setBlock(p,Blocks.WATER.defaultBlockState(),18);
            for(int trial=0;trial<3;trial++) {
                var orca=GreatWhales.ORCA.create(level,EntitySpawnReason.COMMAND);
                var seal=GreySealContent.GREY_SEAL.create(level,EntitySpawnReason.COMMAND);
                try {
                    orca.setNoAi(true);
                    seal.setNoAi(true);
                    orca.snapTo(Vec3.atBottomCenterOf(at));
                    seal.snapTo(Vec3.atBottomCenterOf(at.east(4)));
                    h.assertTrue(level.addFreshEntity(seal),"live quarry");
                    orca.tick();
                    seal.tick();
                    orca.setNoAi(false);
                    var tag=new CompoundTag();
                    var mind=new CompoundTag();
                    mind.putFloat("Hunger",1);
                    tag.put("Mind",mind);
                    orca.mind().load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),tag));
                    var chase=orca.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                            .filter(OrcaSealChaseGoal.class::isInstance).map(OrcaSealChaseGoal.class::cast).findFirst().orElseThrow();
                    h.assertTrue(chase.canUse(),"hungry adult acquires wild seal");
                    chase.start();
                    seal.setDeltaMovement(0,0,.1);
                    chase.tick();
                    var swim=orca.getMoveControl();
                    swim.tick();
                    h.assertTrue(swim.hasWanted()&&swim.getWantedZ()>seal.getZ()&&orca.getSpeed()>0,"active intercept");
                    if(trial==0) {
                        seal.discard();
                        h.assertFalse(chase.canContinueToUse(),"another pod member took the seal");
                    } else if(trial==1) {
                        seal.setCustomName(Component.literal("Safe"));
                        chase.tick(); // The selector can skip the continuation check.
                        swim.tick();
                        h.assertTrue(!chase.pursuing()&&!swim.hasWanted()&&orca.getSpeed()==0,"release on the same tick");
                    } else swim.setWantedPosition(swim.getWantedX(),swim.getWantedY(),swim.getWantedZ(),1);
                    chase.stop();
                    swim.tick();
                    if(trial==2) h.assertTrue(swim.hasWanted()&&swim.getSpeedModifier()==1&&orca.getSpeed()>0,"replacement order");
                    else h.assertTrue(!swim.hasWanted()&&orca.getSpeed()==0,"no stale thrust");
                } finally {
                    if(!seal.isRemoved()) seal.discard();
                    orca.discard();
                }
            }
        } finally {
            for(int i=0;i<pool.size();i++) level.setBlock(pool.get(i),saved.get(i),18);
        }
        h.succeed();
    }

    @GameTest public void shoebillCannotLureThroughANewWall(GameTestHelper helper) {
        lure(helper,false,false);
    }
    @GameTest public void shoebillReleasesItsRouteWhenSightIsLost(GameTestHelper helper) {
        lure(helper,true,false);
    }
    @GameTest public void shoebillKeepsIndependentFishRoute(GameTestHelper helper) {
        lure(helper,true,true);
    }

    private static void lure(GameTestHelper helper,boolean started,boolean replaced) {
        var level=helper.getLevel();
        var bank=helper.absolutePos(new BlockPos(1,3,3));
        var wall=bank.east(2);
        var pool=bank.east(4).below();
        var cells=java.util.List.of(bank.below(),wall,pool,pool.west(),pool.west(2),pool.west(3),
                pool.north(),pool.north(2));
        var saved=cells.stream().map(level::getBlockState).toList();
        var bird=ShoebillContent.TYPE.create(level,EntitySpawnReason.NATURAL);
        var cod=net.minecraft.world.entity.EntityTypes.COD.create(level,EntitySpawnReason.NATURAL);
        try {
            level.setBlock(bank.below(),Blocks.CLAY.defaultBlockState(),18);
            level.setBlock(wall,Blocks.AIR.defaultBlockState(),18);
            for(int i=2;i<cells.size();i++)level.setBlock(cells.get(i),Blocks.WATER.defaultBlockState(),18);
            bird.snapTo(Vec3.atBottomCenterOf(bank));
            bird.setOnGround(true);
            cod.snapTo(Vec3.atBottomCenterOf(pool).add(0,.35,0));
            cod.setNoAi(true);
            cod.setNoGravity(true);
            helper.assertTrue(level.addFreshEntity(cod),"live cod");
            cod.tick();
            var nav=cod.getNavigation();
            var goal=bird.displayGoal();
            helper.assertTrue(goal.canUse()&&nav.isDone(),"visible fish waiting in the pool");
            goal.start();
            for(int i=1;i<36;i++)goal.tick();
            helper.assertTrue(nav.isDone(),"no premature lure");
            if(started) {
                goal.tick();
                helper.assertTrue(!nav.isDone()&&nav.getPath().getTarget().equals(bank.east().below()),"real swim route");
                // Replan using the existing target (as vanilla does), or issue a different order.
                var first=nav.getPath();
                var destination=replaced?pool.north(2):first.getTarget();
                nav.stop();
                var route=nav.createPath(destination,replaced?0:1);
                helper.assertTrue(route!=null&&route!=first&&route.canReach()&&nav.moveTo(route,1),"fresh swim route");
                for(int i=37;i<42;i++)goal.tick();
            }
            // The stone hides the fish without obstructing the swim path below the surface.
            level.setBlockAndUpdate(wall,Blocks.STONE.defaultBlockState());
            var prior=nav.getPath();
            helper.assertTrue(!bird.hasLineOfSight(cod)&&level.getBlockState(wall.below()).is(Blocks.WATER),
                    "sight blocked over a continuous pool");
            goal.tick(); // tick 36 or 42, without selector cleanup
            helper.assertTrue(bird.fishing()==Shoebill.FREE&&!goal.canContinueToUse(),"bird lost sight");
            goal.stop();
            if(replaced)helper.assertTrue(nav.getPath()==prior&&!nav.isDone(),"independent route preserved");
            else helper.assertTrue(nav.isDone(),"no hidden fish lure");
        } finally {
            bird.discard();
            cod.discard();
            for(int i=0;i<cells.size();i++)level.setBlock(cells.get(i),saved.get(i),18);
        }
        helper.succeed();
    }

    @GameTest(maxTicks=100) public void shoebillCancelsPendingLure(GameTestHelper helper) {
        delayedLure(helper,false,false);
    }
    @GameTest(maxTicks=100) public void shoebillCancelsPendingLureAfterFishStopped(GameTestHelper helper) {
        delayedLure(helper,true,false);
    }
    @GameTest(maxTicks=100) public void shoebillPreservesPendingSameCellOrder(GameTestHelper helper) {
        delayedLure(helper,false,true);
    }

    private static void delayedLure(GameTestHelper h,boolean stopped,boolean replaced) {
        // Allow an immediate replan even on a level whose clock began at zero.
        h.runAfterDelay(25,()->{
            var level=h.getLevel();
            var bank=h.absolutePos(new BlockPos(1,3,3));
            var pool=bank.east(4).below();
            var wall=bank.east(2);
            for(int x=0;x<=5;x++) for(int z=-1;z<=1;z++) {
                level.setBlock(bank.offset(x,-2,z),Blocks.CLAY.defaultBlockState(),18);
                level.setBlock(bank.offset(x,-1,z),(z==0&&x>0&&x<5?Blocks.WATER:Blocks.CLAY).defaultBlockState(),18);
            }
            var bird=ShoebillContent.TYPE.create(level,EntitySpawnReason.NATURAL);
            var cod=net.minecraft.world.entity.EntityTypes.COD.create(level,EntitySpawnReason.NATURAL);
            bird.snapTo(Vec3.atBottomCenterOf(bank));
            bird.setOnGround(true);
            cod.snapTo(Vec3.atBottomCenterOf(pool).add(0,.35,0));
            cod.setNoAi(true);
            cod.setNoGravity(true);
            h.assertTrue(level.addFreshEntity(cod),"live cod");
            cod.tick();
            var nav=cod.getNavigation();
            var goal=bird.displayGoal();
            h.assertTrue(goal.canUse()&&nav.isDone(),"visible fish");
            goal.start();
            for(int i=1;i<=36;i++) goal.tick();
            h.assertTrue(!nav.isDone(),"lure at 36");
            var original=nav.getPath().getTarget();
            if(replaced) {
                nav.stop();
                var copy=new BlockPos(original.getX(),original.getY(),original.getZ());
                var order=nav.createPath(copy,1);
                h.assertTrue(order!=null&&order.getTarget()!=original&&order.getTarget().equals(original)
                        &&nav.moveTo(order,1.15),"independent order to the same cell");
            }
            var target=nav.getPath().getTarget();
            nav.recomputePath();
            var prior=nav.getPath();
            h.assertTrue(prior!=null&&prior.getTarget()==target&&nav.shouldRecomputePath(wall),"immediate replan");
            level.setBlockAndUpdate(wall,Blocks.STONE.defaultBlockState());
            if(nav.shouldRecomputePath(wall))nav.recomputePath();
            h.assertTrue(!nav.isDone()&&!nav.shouldRecomputePath(wall)&&!bird.hasLineOfSight(cod),"queued retry");
            if(stopped)nav.stop();
            for(int i=37;i<=42;i++) goal.tick();
            h.assertTrue(bird.fishing()==Shoebill.FREE&&!goal.canContinueToUse(),"lost sight at 42");
            goal.stop();
            h.assertTrue(replaced?nav.getPath()==prior:nav.isDone(),"release only the owned path");
            // Other tests bring visitors to this level. Keep the cod during the cooldown
            // only after the wild encounter and its ownership checks have finished.
            cod.setPersistenceRequired();
            h.runAfterDelay(23,()->{
                h.assertTrue(cod.isAlive()&&cod.isInWater()&&cod.blockPosition().equals(pool),"cod stayed in lane, alive="+cod.isAlive()
                        +" wet="+cod.isInWater()+" removal="+cod.getRemovalReason()
                        +" actual="+cod.position()+" expected="+pool+" water="+level.getFluidState(pool));
                nav.tick(); // Frozen fish. Only a delayed replan can build a fresh route here.
                if(replaced)h.assertTrue(!nav.isDone()&&nav.getPath()!=prior&&nav.getPath().getTarget()==target,
                        "the replacement still replans");
                else h.assertTrue(nav.isDone(),"the abandoned lure must not restart");
                cod.discard();
                h.succeed();
            });
        });
    }

    @GameTest public void shoebillCannotBiteFromTheOppositeBank(GameTestHelper helper) {
        snap(helper,"moved");
    }
    @GameTest public void shoebillMissesAfterWaterIsRemoved(GameTestHelper helper) {
        snap(helper,"dry");
    }
    @GameTest public void shoebillCannotReachFishThatSwamPastItsBill(GameTestHelper helper) {
        snap(helper,"escaped");
    }
    @GameTest public void shoebillCatchesWithinReachAndFinishesItsClamp(GameTestHelper helper) {
        snap(helper,"catch");
    }

    private static void snap(GameTestHelper helper,String trial) {
        var level=helper.getLevel();
        var bank=helper.absolutePos(new BlockPos(1,3,3));
        var pool=bank.east().below();
        var cells=java.util.List.of(bank.below(),pool,pool.east(),pool.east(2),bank.east(4).below());
        var saved=cells.stream().map(level::getBlockState).toList();
        var bird=ShoebillContent.TYPE.create(level,EntitySpawnReason.NATURAL);
        var cod=net.minecraft.world.entity.EntityTypes.COD.create(level,EntitySpawnReason.NATURAL);
        try {
            for(int i=0;i<cells.size();i++)
                level.setBlock(cells.get(i),(i==0||i==4?Blocks.CLAY:Blocks.WATER).defaultBlockState(),18);
            var start=Vec3.atBottomCenterOf(bank);
            bird.snapTo(start);
            bird.setOnGround(true);
            bird.setHealth(8);
            cod.snapTo(start.add(1.21,-.58,0)); // Same approach as ShoebillClientTest.
            cod.setNoGravity(true);
            cod.setNoAi(true);
            helper.assertTrue(level.addFreshEntity(cod),"wild cod added");
            cod.tick();
            helper.assertTrue(RiverHunt.wild(bird,cod)&&cod.blockPosition().equals(pool),"submerged wild cod");
            float initial=cod.getHealth();
            var selector=new net.minecraft.world.entity.ai.goal.GoalSelector();
            selector.addGoal(2,bird.displayGoal());
            // Start on a full selector pass. Fall begins on 36, impact is running-goals-only on 42.
            for(int tick=1;tick<=41;tick++) {
                bird.tickCount++;
                if(tick%2==1)selector.tick();else selector.tickRunningGoals(false);
                helper.assertTrue(bird.fishing()==(tick<36?Shoebill.STILL:Shoebill.FALL),"wind-up "+tick);
            }
            if(trial.equals("moved"))bird.setPos(start.add(4,0,0));
            if(trial.equals("dry")) {
                level.setBlock(pool,Blocks.AIR.defaultBlockState(),18);
                helper.assertTrue(cod.isInWater()&&level.getFluidState(pool).isEmpty(),"old fish sample, dry cell");
            }
            if(trial.equals("escaped"))cod.setPos(cod.position().add(.8,0,0));
            helper.assertTrue(bird.hasLineOfSight(cod),"unblocked strike lane");
            bird.tickCount++;
            selector.tickRunningGoals(false);
            if(trial.equals("catch")) {
                helper.assertTrue(!cod.isAlive()&&bird.getHealth()==10&&bird.fishing()==Shoebill.CLAMP,"normal catch");
                selector.tick();
                helper.assertTrue(bird.fishing()==Shoebill.CLAMP&&bird.getHealth()==10,"finish one catch");
            } else {
                helper.assertTrue(cod.isAlive()&&cod.getHealth()==initial&&bird.getHealth()==8,"no remote meal "+trial);
                if(trial.equals("moved"))helper.assertTrue(bird.fishing()==Shoebill.FREE,"lost stance cancels the snap");
            }
        } finally {
            bird.discard();
            if(!cod.isRemoved())cod.discard();
            for(int i=0;i<cells.size();i++)level.setBlock(cells.get(i),saved.get(i),18);
        }
        helper.succeed();
    }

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
    @GameTest public void hummingbirdReturnsToFedPatchAfterRest(GameTestHelper h) {
        long clock=h.getLevel().getDefaultClockTime();
        try {
            h.setTime(6000);
            // Same two fresh blooms, distance and random stream. Only the side of the earlier meal differs.
            h.assertTrue(returnDart(h,-1,true,false)==-1&&returnDart(h,1,true,false)==1,"returned to the fed side");
            h.assertTrue(returnDart(h,-1,false,false)==returnDart(h,1,false,false),"a broken sip taught no patch");
            h.assertTrue(returnDart(h,-1,true,true)==1,"a rival holds the familiar bloom");
        } finally {h.setTime(clock);}
        h.succeed();
    }

    private static int returnDart(GameTestHelper h,int side,boolean finish,boolean rival) {
        var level=h.getLevel();
        var centre=h.absolutePos(new BlockPos(4,18,3));
        var old=centre.offset(4*side,0,3*side);
        var west=centre.offset(-3,0,-3);
        var east=centre.offset(3,0,3);
        var cells=java.util.List.of(old.below(),west.below(),east.below(),old,west,east);
        var saved=cells.stream().map(level::getBlockState).toList();
        var bird=FaunaTwoContent.HUMMINGBIRD.create(level,EntitySpawnReason.COMMAND);
        var goal=bird.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                .filter(g->g.getClass().getEnclosingClass()==Hummingbird.class).findFirst().orElseThrow();
        var claims=org.realisticworldgen.fabric.mob.Spots.Claims.of(level);
        var other=java.util.UUID.randomUUID();
        long now=level.getGameTime();
        try {
            for(var soil:cells.subList(0,3))level.setBlock(soil,Blocks.DIRT.defaultBlockState(),18);
            level.setBlock(old,Blocks.DANDELION.defaultBlockState(),18);
            bird.snapTo(Vec3.atCenterOf(old));
            startRound(h,goal);
            bird.snapTo(bird.hoverPoint());
            goal.tick();
            if(!finish)level.setBlock(old,Blocks.AIR.defaultBlockState(),18);
            int ticks=0;
            while(goal.canContinueToUse()&&ticks<=FlowerVisit.HOVER_MOST){bird.tickCount++;goal.tick();ticks++;}
            h.assertTrue(finish?ticks>=FlowerVisit.HOVER_LEAST&&ticks<=FlowerVisit.HOVER_MOST:ticks==1,"first sip duration");
            goal.stop();
            bird.snapTo(Vec3.atCenterOf(centre));
            for(int i=0;i<FlowerVisit.REST_LEAST;i++) {
                h.assertTrue(!goal.canUse(),"no early return");
                bird.tickCount++;
            }
            bird.tickCount+=FlowerVisit.REST_MOST-FlowerVisit.REST_LEAST;
            for(var fresh:java.util.List.of(west,east))level.setBlock(fresh,Blocks.DANDELION.defaultBlockState(),18);
            if(rival)h.assertTrue(claims.claim(west,FlowerVisit.CLAIM,other,1,now),"rival first");
            bird.getRandom().setSeed(0);
            startRound(h,goal);
            var target=BlockPos.containing(bird.hoverPoint());
            h.assertTrue(target.equals(west)||target.equals(east),"a fresh bloom, never the old cell");
            h.assertTrue(claims.held(target,FlowerVisit.CLAIM,now),"reserved the fresh bloom");
            bird.snapTo(bird.hoverPoint());
            goal.tick();
            for(int i=1;i<FlowerVisit.HOVER_LEAST;i++){bird.tickCount++;goal.tick();}
            h.assertTrue(goal.canContinueToUse(),"held the second sip");
            level.setBlock(target,Blocks.AIR.defaultBlockState(),18);
            goal.tick();
            h.assertTrue(bird.hoverPoint()==null&&!claims.held(target,FlowerVisit.CLAIM,now),"return cancelled on removal");
            return target.equals(west)?-1:1;
        } finally {
            goal.stop();
            claims.releaseAll(bird.getUUID());
            claims.releaseAll(other);
            bird.discard();
            for(int i=0;i<cells.size();i++)level.setBlock(cells.get(i),saved.get(i),18);
        }
    }

    @GameTest public void hummingbirdUnloadsBeforeReachingBloom(GameTestHelper h) {
        var level=h.getLevel();
        long clock=level.getDefaultClockTime();
        var bloom=h.absolutePos(new BlockPos(3,18,3));
        var old=level.getBlockState(bloom);
        var soil=level.getBlockState(bloom.below());
        var bird=FaunaTwoContent.HUMMINGBIRD.create(level,EntitySpawnReason.NATURAL);
        var goal=bird.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                .filter(g->g.getClass().getEnclosingClass()==Hummingbird.class).findFirst().orElseThrow();
        var claims=org.realisticworldgen.fabric.mob.Spots.Claims.of(level);
        var rival=java.util.UUID.randomUUID();
        try {
            h.setTime(6000);
            level.setBlock(bloom.below(),Blocks.DIRT.defaultBlockState(),18);
            level.setBlock(bloom,Blocks.DANDELION.defaultBlockState(),18);
            bird.snapTo(Vec3.atCenterOf(bloom.east(3)));
            startRound(h,goal);
            long now=level.getGameTime();
            h.assertTrue(claims.held(bloom,FlowerVisit.CLAIM,now),"reserved before unload");
            bird.setRemoved(net.minecraft.world.entity.Entity.RemovalReason.UNLOADED_TO_CHUNK);
            h.assertTrue(bird.hoverPoint()==null&&claims.claim(bloom,FlowerVisit.CLAIM,rival,1,now),
                    "unloading the visitor freed its bloom immediately");
            goal.stop();
            h.assertTrue(claims.refresh(bloom,FlowerVisit.CLAIM,rival,now),"late stop left the new visitor alone");
        } finally {
            h.setTime(clock);
            claims.releaseAll(bird.getUUID());
            claims.releaseAll(rival);
            if(!bird.isRemoved())bird.discard();
            level.setBlock(bloom,old,18);
            level.setBlock(bloom.below(),soil,18);
        }
        h.succeed();
    }

    private static void startRound(GameTestHelper h,net.minecraft.world.entity.ai.goal.Goal goal) {
        for(int i=0;i<FlowerVisit.SCAN_EVERY;i++)if(goal.canUse()){goal.start();return;}
        h.assertTrue(false,"flower visit never started");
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

    @GameTest public void snowLeopardCannotSwipeThroughNewStone(GameTestHelper h) {
        leopardSwipe(h,true);
    }
    @GameTest public void snowLeopardStillSwipesAfterItsHiss(GameTestHelper h) {
        leopardSwipe(h,false);
    }

    private static void leopardSwipe(GameTestHelper h,boolean blocked) {
        var level=h.getLevel();
        var wall=h.absolutePos(new BlockPos(3,2,3));
        var lower=level.getBlockState(wall);
        var upper=level.getBlockState(wall.above());
        var cat=SnowLeopardContent.SNOW_LEOPARD.create(level,EntitySpawnReason.NATURAL);
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        try {
            var centre=Vec3.atBottomCenterOf(wall);
            cat.snapTo(centre.add(-.95,0,0));
            player.snapTo(centre.add(.95,0,0));
            cat.setNoAi(true);
            cat.setNoGravity(true);
            h.assertTrue(cat.getBoundingBox().maxX<wall.getX()&&player.getBoundingBox().minX>wall.getX()+1,
                    "both bodies clear of the future wall");
            h.assertTrue(cat.hurtServer(level,level.damageSources().playerAttack(player),1),"real provocation");
            cat.setDeltaMovement(Vec3.ZERO);
            var goal=new SnowLeopardDefendGoal(cat);
            h.assertTrue(goal.canUse(),"nearby attacker");
            goal.start();
            float health=player.getHealth();
            for(int i=1;i<=SnowLeopardDefendGoal.HISS_TICKS;i++) {
                goal.tick();
                h.assertTrue(cat.hissSync()==i+1&&player.getHealth()==health,"full harmless hiss");
            }
            h.assertTrue(cat.getSensing().hasLineOfSight(player),"visible before cover");
            if(blocked) {
                level.setBlock(wall,Blocks.STONE.defaultBlockState(),18);
                level.setBlock(wall.above(),Blocks.STONE.defaultBlockState(),18);
            }
            h.assertTrue(cat.hasLineOfSight(player)!=blocked,"actual impact sight");
            goal.tick();
            h.assertTrue(blocked?player.getHealth()==health:player.getHealth()<health,"damage only in the open");
            h.assertTrue(!goal.canContinueToUse()&&cat.hissSync()==0,"round ended");
            cat.aiStep();
            h.assertTrue((cat.work()==SnowLeopard.Work.SWIPE)!=blocked,"swipe pose only in the open");
            goal.stop();
            h.assertTrue(!goal.canUse(),"cooldown after either outcome");
        } finally {
            if(blocked) {
                level.setBlock(wall,lower,18);
                level.setBlock(wall.above(),upper,18);
            }
            cat.discard();
            player.discard();
        }
        h.succeed();
    }
}
