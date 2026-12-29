package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.realisticworldgen.fabric.SavannaLife;
import org.realisticworldgen.fabric.TermiteNestBlockEntity;
import org.realisticworldgen.fabric.WorldgenContent;
import org.realisticworldgen.fabric.mob.OpenMoundGoal;

/** Run the social and habitat scenarios in the full Fabric suite as well as isolated probes. */
public class SocialHabitatGameTests {
    @GameTest
    public void anteaterSamplesOnlyAWorkingAntHill(GameTestHelper h) {
        var level=h.getLevel();
        var home=h.absolutePos(new BlockPos(3,2,3));
        long clock=level.getDefaultClockTime();
        var adult=SavannaLife.GIANT_ANTEATER.create(level,EntitySpawnReason.COMMAND);
        var line=AntContent.TRAIL.create(level,EntitySpawnReason.NATURAL);
        var goal=adult.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                .filter(AntTrailProbe.class::isInstance).findFirst().orElseThrow();
        try {
            h.setTime(1000);
            for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++)
                level.setBlock(home.offset(x,-1,z),(x*x+z*z<=5?Blocks.COARSE_DIRT:Blocks.GRASS_BLOCK).defaultBlockState(),3);
            var hill=AntContent.MOUND.defaultBlockState().setValue(AntMoundBlock.GARNETS,2);
            level.setBlock(home,hill,3);
            h.assertTrue(line.placeAt(level,home.above())&&level.addFreshEntity(line),"working line");
            var along=Direction.fromYRot(line.getYRot());
            var flank=home.relative(along).relative(along.getClockWise(),2);
            var barrier=home.relative(along).relative(along.getClockWise());
            adult.snapTo(Vec3.atBottomCenterOf(flank));
            adult.setOnGround(true);
            adult.setDeltaMovement(0,-.0784,0);
            adult.getRandom().setSeed(42);
            adult.setHealth(10);
            level.setBlock(barrier,Blocks.GLASS.defaultBlockState(),3);
            h.assertFalse(goal.canUse(),"cannot reach through glass");
            level.setBlock(barrier,Blocks.AIR.defaultBlockState(),3);
            adult.tickCount=60;
            // Real selector and move control on a dry clearing. No forced goal, yaw or position after release.
            int feeding=0;
            for(int i=0;i<96&&feeding<60;i++) {
                adult.tickCount++;
                adult.aiStep();
                if(adult.doing()==org.realisticworldgen.fabric.mob.MobBehaviour.Doing.RAID) {
                    h.assertTrue(adult.distanceTo(line)<1.7&&Math.abs(adult.phase()-feeding/60F)<.001,"reach and timing");
                    feeding++;
                }
            }
            h.assertTrue(feeding==60&&!goal.canContinueToUse(),"one full taste");
            goal.stop();
            h.assertFalse(goal.canUse(),"no immediate repeat");
            h.assertTrue(adult.getHealth()==10&&adult.sips()==0&&adult.shakePhase(.5F)==0
                    &&level.getBlockState(home)==hill&&line.isAlive()&&!line.leaving(),"no meal, damage or depletion");
            adult.tickCount+=1200;
            h.assertTrue(goal.canUse(),"available again after cooldown");
            goal.start();
            goal.tick();
            level.setBlock(home,Blocks.AIR.defaultBlockState(),3);
            goal.tick();
            h.assertTrue(!goal.canContinueToUse()&&adult.phase()==0,"lost hill ends the visit immediately");
        } finally {
            goal.stop();
            line.discard();
            adult.discard();
            h.setTime(clock);
        }
        h.succeed();
    }

    @GameTest
    public void anteaterShakesOnlyAfterTakingALiveWorker(GameTestHelper helper) {
        var level=helper.getLevel();
        long clock=level.getDefaultClockTime();
        var feet=helper.absolutePos(new BlockPos(3,2,3));
        var adult=SavannaLife.GIANT_ANTEATER.create(level,EntitySpawnReason.COMMAND);
        var worker=SavannaLife.TERMITE.create(level,EntitySpawnReason.COMMAND);
        var goal=adult.getGoalSelector().getAvailableGoals().stream().map(w->w.getGoal())
                .filter(OpenMoundGoal.class::isInstance).map(OpenMoundGoal.class::cast).findFirst().orElseThrow();
        try {
            helper.setTime(1000);
            // Two flanks in reach and one farther off keep both retargets local on the flat test level.
            for(var side:java.util.List.of(Direction.WEST,Direction.SOUTH,Direction.EAST)) {
                var wall=feet.relative(side,side==Direction.EAST?2:1);
                level.setBlock(wall,WorldgenContent.TERMITE_MOUND.defaultBlockState(),3);
                level.setBlock(wall.relative(side),WorldgenContent.TERMITE_COMB.defaultBlockState(),3);
                level.setBlock(wall.below(),Blocks.DIRT.defaultBlockState(),3);
            }
            level.setBlock(feet.below(),Blocks.DIRT.defaultBlockState(),3);
            adult.snapTo(Vec3.atBottomCenterOf(feet));
            helper.assertTrue(level.addFreshEntity(adult)&&goal.canUse(),"the registered morning forage finds the flank");
            goal.start();
            var style=OpenMoundGoal.Style.SIP;
            for(int i=0;i<style.tear()+style.feed();i++) goal.tick();
            helper.assertTrue(adult.sips()==1&&adult.shakePhase(.5F)==0,"no live catch at the first scar");
            helper.assertTrue(goal.canContinueToUse(),"a second flank is available");
            for(int i=0;i<style.tear();i++) goal.tick();
            helper.assertTrue(goal.feeding(),"second shallow tear reached feeding");
            // Place the worker after the alarm so the test never rolls a random soldier.
            var nest=feet.north(2);
            level.setBlock(nest,WorldgenContent.TERMITE_NEST.defaultBlockState(),3);
            level.setBlock(feet.north().below(),Blocks.DIRT.defaultBlockState(),3);
            var home=(TermiteNestBlockEntity)level.getBlockEntity(nest);
            // Young status depends only on the low UUID bits. Keep the unique upper half.
            worker.setUUID(new java.util.UUID(worker.getUUID().getMostSignificantBits(),1L));
            worker.setNest(nest,Direction.SOUTH);
            worker.snapTo(Vec3.atBottomCenterOf(feet.north()));
            helper.assertTrue(!worker.young()&&level.addFreshEntity(worker),"live adult termite at the nest door");
            for(int i=1;i<style.feed();i++) goal.tick();
            helper.assertTrue(!worker.finished()&&adult.shakePhase(.5F)==0,"no early shake or consumption");
            goal.tick();
            helper.assertTrue(worker.finished()&&worker.isRemoved()&&home.stored()==TermiteNestBlockEntity.MAX-1,
                    "one worker taken from the real nest");
            helper.assertTrue(adult.sips()==2&&adult.shakePhase(.5F)>0,"the second sip starts a shake");
            goal.stop();
            // The level clock advances even if a retained client's entity tick count is frozen.
            long now=level.getGameTime();
            helper.assertTrue(adult.shakePhaseAt(now+7,0)==.5F,"the catch outlives the goal");
            helper.assertTrue(adult.shakePhaseAt(now+14,0)==0,"the cue ends on time");
            helper.assertTrue(adult.shakePhaseAt(now+60,.5F)==0&&adult.shakePhaseAt(now-1,.5F)==0,
                    "no stale shake across a long chunk unload or a backward clock jump");
        } finally {
            worker.discard();
            adult.discard();
            helper.setTime(clock);
        }
        helper.succeed();
    }

    @GameTest
    public void anteaterLeavesAnUnreachableScar(GameTestHelper helper) {
        var level=helper.getLevel();
        long clock=level.getDefaultClockTime();
        var wall=helper.absolutePos(new BlockPos(5,2,3));
        var adult=SavannaLife.GIANT_ANTEATER.create(level,EntitySpawnReason.COMMAND);
        var goal=adult.getGoalSelector().getAvailableGoals().stream().map(w->w.getGoal())
                .filter(OpenMoundGoal.class::isInstance).map(OpenMoundGoal.class::cast).findFirst().orElseThrow();
        try {
            helper.setTime(1000);
            for(int x=-4;x<=1;x++)level.setBlock(wall.offset(x,-1,0),Blocks.DIRT.defaultBlockState(),3);
            level.setBlock(wall,WorldgenContent.TERMITE_MOUND.defaultBlockState(),3);
            level.setBlock(wall.east(),WorldgenContent.TERMITE_COMB.defaultBlockState(),3);
            adult.snapTo(Vec3.atBottomCenterOf(wall.west()));
            helper.assertTrue(level.addFreshEntity(adult)&&goal.canUse(),"adult can reach the wall");
            goal.start();
            for(int i=0;i<OpenMoundGoal.Style.SIP.tear()+8;i++)goal.tick();
            helper.assertTrue(goal.feeding()&&adult.sips()==0,"opened the flank but has not finished feeding");

            // Hold the adult away from the opened scar, then allow a brief return.
            var away=Vec3.atBottomCenterOf(wall.west(4));
            adult.snapTo(away);
            for(int i=0;i<7;i++)goal.tick();
            helper.assertTrue(goal.canContinueToUse()&&adult.phase()==0,"work pauses out of reach");
            adult.snapTo(Vec3.atBottomCenterOf(wall.west()));
            goal.tick();
            helper.assertTrue(goal.feeding()&&adult.phase()==8F/OpenMoundGoal.Style.SIP.feed(),
                    "the same sip resumes without advancing it at a distance");

            adult.snapTo(away);
            for(int i=0;i<=200&&goal.canContinueToUse();i++)goal.tick();
            helper.assertTrue(!goal.canContinueToUse()&&!goal.feeding()&&adult.getNavigation().isDone(),
                    "a blocked return must release the goal and navigation");
            helper.assertTrue(adult.sips()==0&&level.getBlockState(wall).is(WorldgenContent.TERMITE_SCAR)
                    &&level.getBlockState(wall.east()).is(WorldgenContent.TERMITE_COMB),"no stale reward or second tear");
        } finally {
            goal.stop();
            adult.discard();
            helper.setTime(clock);
        }
        helper.succeed();
    }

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

    @GameTest
    public void bucketedSeahorseFreesMateAcrossDimensions(GameTestHelper helper) {
        var home=helper.getLevel();
        var away=home.getServer().getLevel(Level.END);
        helper.assertTrue(away!=null&&away!=home,"independent capture dimension");
        var type=SeahorseContent.SEAHORSE;
        var first=type.create(home,EntitySpawnReason.COMMAND);
        var mate=type.create(home,EntitySpawnReason.COMMAND);
        var released=type.create(home,EntitySpawnReason.BUCKET);
        var at=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2,2,2)));
        first.snapTo(at);
        mate.snapTo(at.add(1,0,0));
        released.snapTo(at);
        first.setMale(true);
        first.setVariant(SeahorseRules.Variant.BROWN);
        first.setFromBucket(true);
        mate.setMale(false);
        mate.setFromBucket(true);
        try {
            helper.assertTrue(home.addFreshEntity(first)&&home.addFreshEntity(mate)&&first.bond(mate),"initial pair");
            // Use the dimension transfer copy path. Keep every remote copy detached to avoid chunk tickets.
            var moved=type.create(away,EntitySpawnReason.DIMENSION_TRAVEL);
            moved.restoreFrom(first);
            var stale=type.create(away,EntitySpawnReason.DIMENSION_TRAVEL);
            stale.restoreFrom(first);
            var duplicate=type.create(away,EntitySpawnReason.DIMENSION_TRAVEL);
            duplicate.restoreFrom(first);
            duplicate.discard();
            helper.assertTrue(first.getUUID().equals(mate.pairId()),"a duplicate cannot free a live original's mate");
            first.remove(Entity.RemovalReason.CHANGED_DIMENSION);
            helper.assertTrue(first.getUUID().equals(moved.getUUID())&&mate.getUUID().equals(moved.pairId())
                    &&moved.getUUID().equals(mate.pairId()),"transfer retains the bond");
            helper.assertTrue(away.getEntity(mate.getUUID())==null&&away.getEntityInAnyDimension(mate.getUUID())==mate
                    &&away.getEntityInAnyDimension(moved.getUUID())==null,"only the distant mate is indexed");
            var bucket=moved.getBucketItemStack();
            moved.saveToBucketTag(bucket);
            var data=bucket.get(DataComponents.BUCKET_ENTITY_DATA).copyTag();
            helper.assertTrue(mate.paired()&&!data.contains("Pair"),"saving neither frees nor copies the bond");
            moved.discard();
            helper.assertFalse(mate.paired(),"capture must free the loaded mate across dimensions");
            released.loadFromBucketTag(data);
            released.setFromBucket(true);
            helper.assertTrue(home.addFreshEntity(released)&&!released.getUUID().equals(first.getUUID())
                    &&released.male()&&released.variant()==SeahorseRules.Variant.BROWN&&released.bond(mate),"new pair");
            helper.assertTrue(mate.getUUID().equals(stale.pairId()),"old snapshot still names this mate");
            stale.discard();
            helper.assertTrue(released.getUUID().equals(mate.pairId())&&mate.getUUID().equals(released.pairId())
                    &&mate.fromBucket()&&released.fromBucket(),"a stale outgoing link cannot break the new pair");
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
