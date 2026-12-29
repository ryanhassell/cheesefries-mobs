package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Bucketable;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import org.realisticworldgen.fabric.mob.BedRefugeGoal;
import org.realisticworldgen.fabric.mob.DabbleGoal;
import org.realisticworldgen.fabric.DeepFloorLife;
import org.realisticworldgen.fabric.mob.GatherGoal;
import org.realisticworldgen.planet.season.SeasonCalendar.Season;
import java.util.ArrayList;
import java.util.UUID;
import java.util.function.Predicate;

public class AquaticBoundaryGameTests {
    @GameTest
    public void parrotfishRoundsTheLipOfItsCoralHead(GameTestHelper helper) {
        var level=helper.getLevel();
        var head=helper.absolutePos(new BlockPos(3,3,3));
        var cells=new ArrayList<BlockPos>();
        var before=new ArrayList<BlockState>();
        try {
            for(var p:BlockPos.betweenClosed(head.offset(-3,-2,-3),head.offset(3,2,3))) {
                cells.add(p.immutable());
                before.add(level.getBlockState(p));
                boolean ledge=p.getX()==head.getX()+1&&p.getZ()==head.getZ()&&p.getY()<=head.getY();
                var block=p.equals(head)?Blocks.BRAIN_CORAL_BLOCK:ledge?Blocks.STONE:Blocks.WATER;
                level.setBlock(p,block.defaultBlockState(),18);
            }
            var fish=ParrotfishContent.TYPE.create(level,EntitySpawnReason.NATURAL);
            var start=Vec3.atBottomCenterOf(head);
            fish.snapTo(start.add(0,-.7,0),90,0);
            fish.setDeltaMovement(Vec3.ZERO);
            // Exercise PelagicFish travel, including real collision. Stop on arrival,
            // before any meal can finish, regardless of the world's current clock.
            boolean outside=false,arrived=false;
            var reef=new net.minecraft.world.phys.AABB(head);
            for(int i=0;i<140&&!arrived;i++) {
                fish.tickCount++;
                fish.travelInWater(Vec3.ZERO,0,false,fish.getY());
                var box=fish.getBoundingBox();
                helper.assertTrue(!reef.intersects(box),"never pass through the coral");
                if(box.minY<head.getY()+1&&(box.maxX<=reef.minX||box.minX>=reef.maxX
                        ||box.maxZ<=reef.minZ||box.minZ>=reef.maxZ))outside=true;
                arrived=fish.getY()>=head.getY()+1&&fish.position().subtract(start).horizontalDistanceSqr()<.15;
            }
            helper.assertTrue(outside&&arrived,"leave the underside and return over the same reef");
            helper.assertTrue(level.getBlockState(head).is(Blocks.BRAIN_CORAL_BLOCK),"coral intact");
        } finally {
            for(int i=0;i<cells.size();i++)level.setBlock(cells.get(i),before.get(i),18);
        }
        helper.succeed();
    }

    @GameTest
    public void archerfishPracticeChecksTheLeafAgainAtImpact(GameTestHelper helper) {
        var level=helper.getLevel();
        var local=new BlockPos(3,3,3);
        var leaf=helper.absolutePos(local);
        var fish=SmallFaunaContent.ARCHERFISH.create(level,EntitySpawnReason.COMMAND);
        fish.snapTo(Vec3.atCenterOf(leaf.below(2)));
        class Hits implements ArcherfishTargets.Fx {
            int splashes,crumbs,shots,hits;
            @Override public void particles(ParticleOptions p,double x,double y,double z,int n,double dx,double dy,double dz,double speed) {
                if(p==ParticleTypes.SPLASH)splashes+=n;
                if(p instanceof BlockParticleOption block) {
                    helper.assertTrue(block.getState().is(Blocks.OAK_LEAVES),"replacement block emitted crumbs");
                    crumbs+=n;
                }
            }
            @Override public void sound(SoundEvent sound,double x,double y,double z,float volume,float pitch) {
                if(sound==ArcherfishTargets.spitSound())shots++;
                if(sound==ArcherfishTargets.hitSound())hits++;
            }
        }
        for(int pass=0;pass<3;pass++) {
            helper.setBlock(local.below(),Blocks.AIR);
            helper.setBlock(local,Blocks.OAK_LEAVES);
            var aim=ArcherfishTargets.search(level,fish.getX(),fish.getZ(),leaf.getY()-1.1,false,
                    box->java.util.List.of(),new ArcherfishTargets.Ledger(),level.getGameTime());
            helper.assertTrue(aim!=null&&leaf.equals(aim.block()),"exposed leaf acquired");
            if(pass==1)helper.setBlock(local,Blocks.STONE);
            if(pass==2)helper.setBlock(local.below(),Blocks.STONE);
            var fx=new Hits();
            var goal=new SpitGoal(fish) {
                @Override protected ArcherfishTargets.Fx effects() {return fx;}
            };
            helper.assertTrue(!goal.fire(aim),"practice never breaks blocks");
            helper.assertTrue(fx.shots==1&&fx.splashes==ArcherfishTargets.ARC_POINTS,"loaded shot keeps its jet");
            helper.assertTrue(fx.hits==(pass==0?1:0)&&fx.crumbs==(pass==0?4:0),"only the exposed leaf takes a hit");
            helper.assertTrue(level.getBlockState(leaf).is(pass==1?Blocks.STONE:Blocks.OAK_LEAVES),"target preserved");
        }
        helper.succeed();
    }

    @GameTest
    public void bucketingReloadedNewtReturnsOneLead(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2,2,2)));
        var keeper=helper.makeMockPlayer(GameType.SURVIVAL);
        var guest=helper.makeMockPlayer(GameType.SURVIVAL);
        keeper.snapTo(at);
        guest.snapTo(at);
        var name=Component.literal("Reed");
        var first=SmallFaunaContent.NEWT.create(level,EntitySpawnReason.COMMAND);
        first.snapTo(at);
        first.setStage(Newt.Stage.ADULT);
        first.setCustomName(name);
        keeper.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.LEAD,2));
        keeper.interactOn(first,InteractionHand.MAIN_HAND,Vec3.ZERO);
        helper.assertTrue(first.getLeashHolder()==keeper&&keeper.getMainHandItem().getCount()==1,"paid one lead");
        var saved=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
        helper.assertTrue(first.save(saved),"save named newt");
        first.removeLeash();
        first.discard();

        var restored=SmallFaunaContent.NEWT.create(level,EntitySpawnReason.LOAD);
        restored.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),saved.buildResult()));
        helper.assertTrue(restored.mayBeLeashed()&&!restored.isLeashed(),"holder still loading");
        var box=restored.getBoundingBox().inflate(1);
        helper.assertTrue(level.getEntitiesOfClass(ItemEntity.class,box,e->e.getItem().is(Items.LEAD)).isEmpty(),
                "no loose lead before capture");
        guest.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.WATER_BUCKET));
        guest.interactOn(restored,InteractionHand.OFF_HAND,Vec3.ZERO);
        var bucket=guest.getOffhandItem();
        var drops=level.getEntitiesOfClass(ItemEntity.class,box,e->e.getItem().is(Items.LEAD));
        try {
            helper.assertTrue(restored.isRemoved()&&bucket.is(SmallFaunaContent.BUCKET_OF_NEWT)
                    &&name.equals(bucket.get(DataComponents.CUSTOM_NAME)),"capture named newt");
            helper.assertTrue(drops.stream().mapToInt(e->e.getItem().getCount()).sum()==1,"return one saved lead");
        } finally {
            drops.forEach(ItemEntity::discard);
        }
        helper.succeed();
    }

    @GameTest
    public void bucketedFishKeepNestingAndDisplaySex(GameTestHelper helper) {
        checkBucketSex(helper,SmallFaunaContent.BLUEGILL,Bluegill::male);
        checkBucketSex(helper,SmallFaunaContent.MUDSKIPPER,Mudskipper::male);
        helper.succeed();
    }

    private static <T extends Mob & Bucketable> void checkBucketSex(GameTestHelper helper,EntityType<T> type,Predicate<T> male) {
        var level=helper.getLevel();
        // Force opposite UUID rolls for both species, without adding either entity to the level.
        var first=new UUID(1,0);
        var second=new UUID(2,(60L<<8)|1L);
        for(boolean original:new boolean[]{true,false}) {
            var fish=type.create(level,EntitySpawnReason.COMMAND);
            fish.setUUID(original?first:second);
            var name=Component.literal("Pebble");
            fish.setCustomName(name);
            var stack=fish.getBucketItemStack();
            fish.saveToBucketTag(stack);
            var released=type.create(level,EntitySpawnReason.BUCKET);
            var fresh=original?second:first;
            released.setUUID(fresh);
            helper.assertTrue(male.test(fish)==original&&male.test(released)!=original,"opposite natural rolls");
            EntityType.createDefaultStackConfig(level,stack,null).apply(released);
            released.loadFromBucketTag(stack.get(DataComponents.BUCKET_ENTITY_DATA).copyTag());
            released.setFromBucket(true);
            helper.assertTrue(released.getUUID().equals(fresh)&&name.equals(released.getCustomName()),"fresh UUID and same name");
            helper.assertTrue(male.test(released)==original,"retained sex after release "+type);
            var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
            released.saveWithoutId(out);
            var copy=type.create(level,EntitySpawnReason.LOAD);
            copy.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),out.buildResult()));
            helper.assertTrue(copy.getUUID().equals(fresh)&&male.test(copy)==original,"retained sex after reload "+type);
        }
    }

    @GameTest
    public void bluegillGuardCannotPushAFishAfterTeleport(GameTestHelper helper) {
        var level=helper.getLevel();
        var base=helper.absolutePos(new BlockPos(3,3,3));
        var nest=new BlockPos(Bluegill.cell(base.getX()),base.getY(),Bluegill.cell(base.getZ()));
        var centre=Vec3.atCenterOf(nest);
        var water=java.util.List.of(nest.west(),nest,nest.east(),nest.east(2),nest.east(3),nest.east(4));
        var bed=level.getBlockState(nest.below());
        var saved=water.stream().map(level::getBlockState).toList();
        var guard=SmallFaunaContent.BLUEGILL.create(level,EntitySpawnReason.COMMAND);
        var cod=net.minecraft.world.entity.EntityTypes.COD.create(level,EntitySpawnReason.COMMAND);
        var own=new Vec3(-.01,.02,.03);
        try {
            level.setBlock(nest.below(),Blocks.GRAVEL.defaultBlockState(),18);
            for(var cell:water) level.setBlock(cell,Blocks.WATER.defaultBlockState(),18);
            guard.setUUID(new UUID(1,1)); // male, stagger zero
            guard.snapTo(centre);
            guard.setNoAi(true);
            guard.tick();
            guard.tick();
            guard.setNoAi(false);
            var start=centre.add(Bluegill.GUARD_RANGE,0,0);
            cod.snapTo(start);
            helper.assertTrue(level.addFreshEntity(cod),"cod present at guard boundary");
            float health=cod.getHealth();
            for(int pass=1;pass<=5;pass++) {
                int tick=pass*Bluegill.LOOK;
                guard.snapTo(centre);
                cod.snapTo(start);
                guard.nestStep(tick,true);
                helper.assertTrue(nest.equals(guard.nest())&&guard.darts()==pass&&guard.guarding(),"local dart "+pass);
                for(int i=1;i<=Bluegill.LUNGE_TICKS;i++) {
                    if(pass==2&&i==Bluegill.LUNGE_TICKS) cod.setPos(centre.add(12,0,0));
                    guard.setDeltaMovement(own);
                    guard.nestStep(++tick,true);
                }
                if(pass==2) {
                    helper.assertTrue(!guard.guarding()&&guard.getDeltaMovement().equals(own),"target left during dart");
                    continue;
                }
                for(int i=0;i<Bluegill.CHASE_TICKS;i++) {
                    if(i==1&&pass==3) cod.setPos(centre.add(12,0,0));
                    if(i==1&&pass==4) guard.setPos(centre.add(12,0,0));
                    if(i==1&&pass==5) cod.setPos(centre.add(-1,0,0));
                    cod.setDeltaMovement(own);
                    guard.nestStep(++tick,true);
                    if(i==1&&pass>=3) {
                        helper.assertTrue(!guard.guarding()&&cod.getDeltaMovement().equals(own),"no remote or inward push "+pass);
                        guard.snapTo(centre);
                        cod.snapTo(start);
                        cod.setDeltaMovement(own);
                        guard.nestStep(++tick,true);
                        helper.assertTrue(cod.getDeltaMovement().equals(own),"return does not resume a cancelled push");
                        break;
                    }
                    var push=new Vec3(Bluegill.CHASE_DISTANCE/Bluegill.CHASE_TICKS,0,0);
                    helper.assertTrue(cod.getDeltaMovement().equals(push),"outward pulse "+i);
                    cod.setPos(cod.position().add(push));
                }
                if(pass==1) helper.assertTrue(!guard.guarding()&&cod.position().equals(start.add(2,0,0)),
                        "full two-block chase from the edge");
            }
            helper.assertTrue(cod.getHealth()==health&&level.getBlockState(nest.below()).is(Blocks.GRAVEL),"no damage or digging");
        } finally {
            guard.discard();
            cod.discard();
            for(int i=0;i<water.size();i++)level.setBlock(water.get(i),saved.get(i),18);
            level.setBlock(nest.below(),bed,18);
        }
        helper.succeed();
    }

    @GameTest
    public void octopusChecksTheShellsAtItsDenOpening(GameTestHelper helper) {
        var level=helper.getLevel();
        var p=helper.absolutePos(new BlockPos(3,3,3));
        var door=p.north();
        var north=net.minecraft.core.Direction.NORTH;
        var cells=java.util.List.of(p.below(),door.below(),p.above(),p.east(),p.west(),p.south(),p,door);
        var saved=cells.stream().map(level::getBlockState).toList();
        try {
            for(var pos:cells)level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(p,Blocks.WATER.defaultBlockState());
            var pair=org.realisticworldgen.fabric.SeaShellsBlock.laid(2,true,north);
            level.setBlockAndUpdate(door,pair);
            var site=OctopusDens.siteAt(level,p,0);
            helper.assertTrue(site!=null&&site.face()==north,"rock den opens onto the shells");
            var brush=new OctopusMidden();
            byte cue=brush.step(32,0,OctopusMidden.reachable(level,site));
            helper.assertTrue(cue==OctopusMidden.LEFT&&level.getBlockState(door)==pair,"touch near shell without taking it");
            level.setBlockAndUpdate(door,org.realisticworldgen.fabric.SeaShellsBlock.laid(1,true,north));
            helper.assertTrue(brush.step(33,0,OctopusMidden.reachable(level,site))==OctopusMidden.STOP,"only far shell remains");
        } finally {
            for(int i=0;i<cells.size();i++)level.setBlockAndUpdate(cells.get(i),saved.get(i));
        }
        helper.succeed();
    }

    @GameTest
    public void hermitRecognisesOctopusHuntAndReleasesForAir(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(2,3,2));
        var crab=org.realisticworldgen.fabric.ShoreLife.HERMIT_CRAB.create(level,EntitySpawnReason.COMMAND);
        var hunter=OctopusContent.OCTOPUS.create(level,EntitySpawnReason.COMMAND);
        var cells=java.util.List.of(at,at.above(),at.east(),at.east().above(),at.east(2),at.east(2).above());
        var saved=cells.stream().map(level::getBlockState).toList();
        try {
            for(var pos:cells)level.setBlock(pos,Blocks.WATER.defaultBlockState(),18);
            crab.snapTo(Vec3.atBottomCenterOf(at));
            hunter.snapTo(Vec3.atBottomCenterOf(at.east(2)));
            for(var animal:java.util.List.of(crab,hunter)) {
                animal.setNoAi(true);
                animal.tick();
                animal.tick(); // refresh both the water contact and eye immersion flags
                animal.setNoAi(false);
            }
            helper.assertTrue(crab.isUnderWater()&&hunter.isInWater(),"submerged tide pool");
            var door=goal(crab,"ShellDoor");
            // Supply a perceived threat without waiting for the staggered senses tick.
            crab.mind().told(hunter,hunter.position());
            hunter.setMode(Octopus.Mode.REST);
            helper.assertTrue(crab.mind().flightFrom(crab,hunter)==crab.mind().flightFrom(crab,null),"quiet visitor");
            helper.assertFalse(door.canUse(),"resting octopus ignored");
            hunter.beginHunt(crab);
            helper.assertTrue(hunter.getTarget()==null,"private hunt has no vanilla attack target");
            helper.assertTrue(crab.mind().flightFrom(crab,hunter)>crab.mind().flightFrom(crab,null),"recognised predator");
            boolean shut=false;
            for(int i=0;i<24&&!shut;i++)shut=door.canUse();
            helper.assertTrue(shut,"withdraw from the hunt");
            door.start();
            helper.assertTrue(crab.withdrawn()&&door.canContinueToUse(),"shell closed");
            crab.setAirSupply(10);
            crab.mind().tick(crab);
            helper.assertFalse(door.canContinueToUse(),"release the hold for air");
            door.stop();
            helper.assertFalse(crab.withdrawn()||door.canUse(),"no immediate reclose");
            hunter.endHunt();
            helper.assertTrue(crab.mind().flightFrom(crab,hunter)==crab.mind().flightFrom(crab,null),"hunt ended");
        } finally {
            hunter.discard();
            crab.discard();
            for(int i=0;i<cells.size();i++)level.setBlock(cells.get(i),saved.get(i),18);
        }
        helper.succeed();
    }

    @GameTest
    public void hagfishMustKeepTheFoodAtItsMouth(GameTestHelper helper) {
        var level=helper.getLevel();
        var p=helper.absolutePos(new BlockPos(3,3,3));
        var before=level.getBlockState(p);
        var bed=level.getBlockState(p.below());
        var fish=HagfishContent.HAGFISH.create(level,EntitySpawnReason.COMMAND);
        var bait=new ItemEntity(level,p.getX()+.55,p.getY()+.1,p.getZ()+.5,new ItemStack(Items.COD,2));
        var goal=goal(fish,"CarcassGoal");
        try {
            level.setBlock(p.below(),Blocks.MUD.defaultBlockState(),18);
            level.setBlock(p,Blocks.WATER.defaultBlockState(),18);
            fish.snapTo(Vec3.atBottomCenterOf(p).add(-.2,.1,0));
            fish.setNoAi(true);
            fish.tick();
            fish.setNoAi(false);
            fish.setYRot(-90);
            helper.assertTrue(level.addFreshEntity(bait),"two cod");
            bait.setDeltaMovement(Vec3.ZERO);
            bait.tick();
            bait.setPos(p.getX()+.55,p.getY()+.1,p.getZ()+.5);
            bait.setNoPickUpDelay();
            bait.setDeltaMovement(Vec3.ZERO);
            helper.assertTrue(bait.isInWater()&&fish.isInWater()&&goal.canUse(),"wet bait selected");
            goal.start();
            for(int i=1;i<GatherGoal.BITE;i++)goal.tick();
            helper.assertTrue(fish.bite()>.9F,"working the first bite");
            var held=bait.position();
            bait.setPos(p.getX()+.85,held.y,held.z);
            goal.tick();
            helper.assertTrue(fish.bite()==0&&fish.meals().count()==0&&bait.getItem().getCount()==2,"grip slipped");
            bait.setPos(held);
            for(int i=1;i<GatherGoal.BITE;i++)goal.tick();
            helper.assertTrue(bait.getItem().getCount()==2,"new grip needs its own full bite");
            goal.tick();
            helper.assertTrue(bait.getItem().getCount()==1&&fish.meals().count()==1,"one mouthful");
        } finally {
            goal.stop();
            bait.discard();
            fish.discard();
            level.setBlock(p,before,18);
            level.setBlock(p.below(),bed,18);
        }
        helper.succeed();
    }

    private static Goal goal(Mob mob,String name) {
        return mob.getGoalSelector().getAvailableGoals().stream().map(g->g.getGoal())
                .filter(g->g.getClass().getSimpleName().equals(name)).findFirst().orElseThrow();
    }

    @GameTest
    public void isopodLeavesReplacementItemsAlone(GameTestHelper helper) {
        isopodBite(helper,true);
    }

    @GameTest
    public void isopodSyncsTheRemainingBait(GameTestHelper helper) {
        isopodBite(helper,false);
    }

    private static void isopodBite(GameTestHelper helper,boolean swap) {
        var level=helper.getLevel();
        var at=Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3,3,3)));
        var animal=DeepFloorLife.GIANT_ISOPOD.create(level,EntitySpawnReason.COMMAND);
        animal.snapTo(at);
        var bait=new ItemEntity(level,at.x,at.y,at.z,new ItemStack(Items.COD,3));
        helper.assertTrue(level.addFreshEntity(bait),"bait present");
        var gather=new GatherGoal(animal,1);
        try {
            helper.assertTrue(gather.canUse(),"cod selected");
            gather.start();
            for(int i=1;i<GatherGoal.BITE;i++) gather.tick();
            helper.assertTrue(bait.getItem().getCount()==3,"wait for the full bite");
            if(swap) bait.setItem(new ItemStack(Items.DIAMOND,3));
            bait.getEntityData().packDirty();
            gather.tick();
            if(swap) {
                helper.assertTrue(bait.getItem().is(Items.DIAMOND)&&bait.getItem().getCount()==3,"replacement stack intact");
                helper.assertFalse(gather.canContinueToUse(),"stop feeding on the replacement");
            } else {
                helper.assertTrue(bait.getItem().is(Items.COD)&&bait.getItem().getCount()==2,"one cod eaten");
                helper.assertTrue(bait.getEntityData().isDirty(),"remaining count will sync to clients");
            }
        } finally {
            gather.stop();
            bait.discard();
            animal.discard();
        }
        helper.succeed();
    }

    @GameTest
    public void eelCrossingNeedsReachableWaterBeyondTheBank(GameTestHelper helper) {
        var level=helper.getLevel();
        var start=new BlockPos(2,3,4);
        var bank=start.east(2);
        var pool=start.north(3);
        helper.setBlock(start,Blocks.WATER);
        helper.setBlock(start.east(),Blocks.DIRT);
        helper.setBlock(bank.below(),Blocks.DIRT);
        helper.setBlock(bank,Blocks.MANGROVE_ROOTS.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true));
        var from=helper.absolutePos(start);
        var roots=helper.absolutePos(bank);
        var view=new EelRules.LevelSurface(level,from.getY());
        helper.assertTrue(EelRules.plan(view,from.getX(),from.getZ(),false)==null,"no crossing to solid wet roots");
        helper.assertFalse(EelRules.hideAt(level,roots),"roots seal the soft bed");

        helper.setBlock(start.north(),Blocks.DIRT);
        helper.setBlock(start.north(2),Blocks.DIRT);
        helper.setBlock(pool.below(),Blocks.DIRT);
        helper.setBlock(pool,Blocks.SEAGRASS);
        view=new EelRules.LevelSurface(level,from.getY());
        var path=EelRules.plan(view,from.getX(),from.getZ(),false);
        helper.assertTrue(path!=null&&path.size()==3&&path.getLast().pos().equals(helper.absolutePos(pool).above()),
                "take the longer crossing to passable seagrass");
        helper.assertTrue(EelRules.hideAt(level,helper.absolutePos(pool)),"seagrass leaves the bed accessible");

        helper.setBlock(bank,Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true));
        view=new EelRules.LevelSurface(level,from.getY());
        path=EelRules.plan(view,from.getX(),from.getZ(),false);
        helper.assertTrue(path!=null&&path.size()==2&&path.getLast().pos().equals(roots.above()),
                "a bottom slab leaves enough water over it to swim");
        helper.assertFalse(EelRules.hideAt(level,roots),"the bed below the slab remains sealed");
        helper.succeed();
    }

    @GameTest
    public void eelCrossingRechecksAChunkEdgeAndTheBank(GameTestHelper helper) {
        // A one-cell bank at x=-1. Keep the far pond in the fixture even when its chunk is absent.
        var start=new BlockPos(-2,63,4);
        var bank=start.east();
        var pond=bank.east();
        var blocks=new java.util.HashMap<BlockPos,BlockState>();
        blocks.put(start,Blocks.WATER.defaultBlockState());
        blocks.put(bank,Blocks.DIRT.defaultBlockState());
        blocks.put(pond,Blocks.WATER.defaultBlockState());
        class Edge {
            boolean loaded;
            int denied;
        }
        var edge=new Edge();
        var level=(LevelReader)java.lang.reflect.Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
                new Class<?>[]{LevelReader.class},(proxy,method,args)->switch(method.getName()) {
                    case "hasChunkAt" -> java.lang.reflect.InvocationHandler.invokeDefault(proxy,method,args);
                    case "hasChunk" -> {
                        if(!edge.loaded&&(int)args[0]==0) {edge.denied++;yield false;}
                        yield true;
                    }
                    case "getBlockState","getFluidState" -> {
                        var pos=(BlockPos)args[0];
                        if(!edge.loaded&&(pos.getX()>>4)==0) throw new AssertionError("unloaded read at "+pos);
                        var state=blocks.getOrDefault(pos,Blocks.AIR.defaultBlockState());
                        yield method.getName().equals("getBlockState")?state:state.getFluidState();
                    }
                    default -> throw new AssertionError("unexpected level access "+method);
                });
        java.util.function.Supplier<java.util.List<EelRules.Step>> route=()->EelRules.plan(
                new EelRules.LevelSurface(level,start.getY()),start.getX(),start.getZ(),false);
        helper.assertTrue(route.get()==null&&edge.denied>0,"stay put while the pond is unloaded");
        edge.loaded=true;
        var path=route.get();
        helper.assertTrue(path!=null&&path.size()==2&&path.getLast().pos().equals(pond.above()),"recheck the loaded pond");
        blocks.put(pond.below(),Blocks.WATER.defaultBlockState());
        blocks.put(pond,Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true)
                .setValue(BlockStateProperties.SLAB_TYPE,net.minecraft.world.level.block.state.properties.SlabType.TOP));
        helper.assertTrue(route.get()==null,"do not look through a sealed surface to water below");
        blocks.put(pond,Blocks.WATER.defaultBlockState());
        blocks.put(bank,Blocks.STONE.defaultBlockState());
        helper.assertTrue(route.get()==null,"no path over a blocked bank");
        blocks.put(bank,Blocks.WATER.defaultBlockState());
        helper.assertTrue(route.get()==null,"a flooded bank joins the original pond");
        helper.succeed();
    }

    @GameTest
    public void ochreStarsUseTheWaterCellOnceBeforeClimbingTheWall(GameTestHelper helper) {
        var level=helper.getLevel();
        var cell=helper.absolutePos(new BlockPos(3,2,3));
        var cells=java.util.List.of(cell.below(),cell,cell.above(),cell.above(2),cell.above(3),cell.west());
        var before=cells.stream().map(level::getBlockState).toList();
        class PoolStar extends Starfish {
            int checks;
            PoolStar() {
                super(StarfishContent.STARFISH,helper.getLevel());
                setUUID(new UUID(7L<<8,0)); // orange, wall, eligible for a local draw
            }
            @Override protected double thermalHere(net.minecraft.server.level.ServerLevel world) {return .1;}
            @Override protected boolean shelteredHere(BlockPos pos) {
                helper.assertTrue(pos.equals(cell),"sample the water cell before moving to rock");
                checks++;
                return true;
            }
        }
        try {
            level.setBlock(cell.below(),Blocks.STONE.defaultBlockState(),18);
            level.setBlock(cell.west(),Blocks.STONE.defaultBlockState(),18);
            for(int depth:new int[]{1,3,4,0}) {
                for(int i=0;i<4;i++) level.setBlock(cell.above(i),(i<depth?Blocks.WATER:Blocks.AIR).defaultBlockState(),18);
                var star=new PoolStar();
                var start=Vec3.atBottomCenterOf(cell);
                if(depth==3) {
                    star.setPos(start);
                    star.tick();
                } else star.snapTo(start,0,0);
                String expected=depth==1||depth==3?"ochre_purple":"ochre_orange";
                helper.assertTrue(star.settled()&&star.face()==Direction.EAST,"same rock wall at depth "+depth);
                helper.assertTrue(WildlifeJournal.form("starfish",star).equals(expected),"discovery at depth "+depth);
                helper.assertTrue(star.spriteVariant()==star.variant().ordinal(),"sprite follows the discovery");
                star.settle(1,p->false);
                star.tick();
                helper.assertTrue(star.checks==1&&WildlifeJournal.form("starfish",star).equals(expected),"no second choice");
                helper.assertFalse(star.shouldBeSaved(),"starfish stay transient");
                // A sheltered orange draw is eligible only if it actually settled purple.
                ShinyCharm.onSpawn(level,star);
                boolean purple=expected.equals("ochre_purple");
                helper.assertTrue(RareCoat.present(star)==purple
                        && WildlifeJournal.form("starfish",star).equals(purple?"shiny":expected)
                        && star.checks==1&&star.face()==Direction.EAST,"one local check before the rare roll");
            }
        } finally {
            for(int i=0;i<cells.size();i++) level.setBlock(cells.get(i),before.get(i),18);
        }
        helper.succeed();
    }

    @GameTest
    public void starfishSettleBeforeDirectAdmissionAndNeverRerollCopiedData(GameTestHelper h) {
        var level=h.getLevel();
        var pos=Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(3,2,3)));
        class CoolStar extends Starfish {
            CoolStar() {
                super(StarfishContent.STARFISH,level);
                setUUID(new UUID(0x53544152,66000));
                setPos(pos);
            }
            @Override protected double thermalHere(net.minecraft.server.level.ServerLevel world) {return .1;}
        }
        var newStar=new CoolStar();
        h.assertFalse(newStar.settled()||RareCoat.present(newStar),"no decision before direct admission");
        ShinyCharm.onSpawn(level,newStar);
        h.assertTrue(newStar.settled()&&newStar.variant()==Starfish.Variant.OCHRE_PURPLE
                &&RareCoat.present(newStar)&&!newStar.shouldBeSaved(),"first admission settles before selection");
        for(int raw:new int[]{-1,3,9,14,15}) {
            var old=new CoolStar();
            var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
            old.saveWithoutId(out);
            var tag=out.buildResult();
            if(raw>=0) {
                var data=new net.minecraft.nbt.CompoundTag();
                data.putByte(ShinyCharm.COAT_KEY,(byte)raw);
                tag.put(net.fabricmc.fabric.api.attachment.v1.AttachmentTarget.NBT_ATTACHMENT_KEY,data);
            }
            old.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),tag));
            old.setUUID(new UUID(0x53544152,66000));
            old.setPos(pos);
            old.settle(.1,p->false);
            ShinyCharm.onSpawn(level,old);
            h.assertTrue(old.variant()==Starfish.Variant.OCHRE_PURPLE&&!RareCoat.present(old)
                    &&WildlifeMorphs.skinPalette(old)==null&&WildlifeJournal.form("starfish",old).equals("ochre_purple"),
                    "old or absent data cannot grant arms "+raw);
        }
        h.succeed();
    }

    @GameTest
    public void starfishNeedAFullSupportFaceEvenOnAWetBed(GameTestHelper helper) {
        var level=helper.getLevel();
        var water=helper.absolutePos(new BlockPos(3,3,3));
        var bed=water.below();
        var priorWater=level.getBlockState(water);
        var priorBed=level.getBlockState(bed);
        var slab=Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true);
        try {
            level.setBlock(water,Blocks.WATER.defaultBlockState(),18);
            level.setBlock(bed,Blocks.STONE.defaultBlockState(),18);
            helper.assertTrue(Starfish.bedHolds(level,water),"stone seabed supports starfish");
            level.setBlock(bed,slab.setValue(BlockStateProperties.SLAB_TYPE,
                    net.minecraft.world.level.block.state.properties.SlabType.BOTTOM),18);
            helper.assertFalse(Starfish.bedHolds(level,water),"bottom slab leaves an unsupported gap");
            level.setBlock(bed,slab.setValue(BlockStateProperties.SLAB_TYPE,
                    net.minecraft.world.level.block.state.properties.SlabType.TOP),18);
            helper.assertTrue(Starfish.bedHolds(level,water),"wet upper slab reaches the cell above");
            level.setBlock(bed,Blocks.WATER.defaultBlockState(),18);
            helper.assertFalse(Starfish.bedHolds(level,water),"floating in open water");
        } finally {
            level.setBlock(water,priorWater,18);
            level.setBlock(bed,priorBed,18);
        }
        helper.succeed();
    }

    @GameTest
    public void belugasKeepSeasonalDepthInVanillaWater(GameTestHelper helper) {
        var level=helper.getLevel();
        var bed=helper.absolutePos(new BlockPos(2,12,2));
        var cells=java.util.stream.IntStream.rangeClosed(-1,15).mapToObj(bed::above).toList();
        var prior=cells.stream().map(level::getBlockState).toList();
        try {
            for(var pos:cells) level.setBlock(pos,Blocks.AIR.defaultBlockState(),18);
            var whale=BelugaContent.BELUGA.create(level,EntitySpawnReason.COMMAND);
            whale.snapTo(Vec3.atBottomCenterOf(bed));
            for(int depth=1;depth<=15;depth++) {
                level.setBlock(bed.above(depth-1),Blocks.WATER.defaultBlockState(),18);
                for(var pos:java.util.List.of(bed,bed.above(depth-1))) {
                    helper.assertTrue(Beluga.vanillaDepth(level,pos,Season.SUMMER)==(depth>=2&&depth<=14),
                            "river mouth at depth "+depth);
                    helper.assertTrue(Beluga.vanillaDepth(level,pos,Season.WINTER)==(depth>=4),
                            "ice edge at depth "+depth);
                }
                if(depth==1) {
                    helper.assertFalse(whale.checkSpawnRules(level,EntitySpawnReason.NATURAL),"natural pod in puddle");
                    helper.assertTrue(whale.checkSpawnRules(level,EntitySpawnReason.SPAWN_ITEM_USE),"egg unchanged");
                }
                if(depth==4) helper.assertTrue(whale.checkSpawnRules(level,EntitySpawnReason.NATURAL),"all-season depth");
            }
            level.setBlock(bed.above(),Blocks.OAK_SLAB.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED,true),18);
            helper.assertFalse(Beluga.vanillaDepth(level,bed,Season.SUMMER),"blocked above bed");
            helper.assertTrue(Beluga.vanillaDepth(level,bed.above(2),Season.WINTER),"clear above slab");
        } finally {
            for(int i=0;i<cells.size();i++) level.setBlock(cells.get(i),prior.get(i),18);
        }
        helper.succeed();
    }

    @GameTest
    public void fishNeedContiguousWaterAtTheirOwnDepth(GameTestHelper helper) {
        var level=helper.getLevel();
        // The flat GameTest generator's sea level is -63, immediately above its bottom row.
        var pos=helper.absolutePos(new BlockPos(2,2,2)).atY(level.getSeaLevel());
        var cells=java.util.stream.IntStream.rangeClosed(-1,22).mapToObj(pos::above).toList();
        var prior=cells.stream().map(level::getBlockState).toList();
        try {
            for(var cell:cells) level.setBlock(cell,Blocks.AIR.defaultBlockState(),18);
            var water=Blocks.WATER.defaultBlockState();
            level.setBlock(pos,water,18);
            helper.assertFalse(SchoolingWater.herring(level,pos),"herring in a puddle");
            helper.assertFalse(SchoolingWater.depth(level,pos,2,12),"perch in a puddle");
            level.setBlock(pos.below(),water,18);
            for(int n=0;n<=21;n++) {
                level.setBlock(pos.above(n),water,18);
                int depth=n+2;
                helper.assertTrue(SchoolingWater.depth(level,pos,1,6)==(depth<=6),"minnow depth "+depth);
                helper.assertTrue(SchoolingWater.depth(level,pos,2,12)==(depth<=12),"perch depth "+depth);
                helper.assertTrue(SchoolingWater.herring(level,pos)==(n>=4&&n<=20),"herring cover "+n);
            }
            level.setBlock(pos.above(2),Blocks.OAK_STAIRS.defaultBlockState()
                    .setValue(BlockStateProperties.WATERLOGGED,true),18);
            helper.assertFalse(SchoolingWater.herring(level,pos),"blocked column");
            helper.assertTrue(SchoolingWater.depth(level,pos,3,3),"count stops at stair");
        } finally {
            for(int i=0;i<cells.size();i++) level.setBlock(cells.get(i),prior.get(i),18);
        }
        helper.succeed();
    }

    @GameTest
    public void openBankRejectsWaterloggedStairsAndBlockedApproaches(GameTestHelper helper) {
        var level=helper.getLevel();
        var water=helper.absolutePos(new BlockPos(3,2,3));
        var shore=water.west().above();
        var clear=Blocks.WATER.defaultBlockState();
        var stairs=Blocks.OAK_STAIRS.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true);
        var cells=java.util.List.of(water.below(),water,water.above(),shore.below(),shore,shore.above());
        var prior=cells.stream().map(level::getBlockState).toList();
        try {
            for(var cell:cells) level.setBlock(cell,Blocks.AIR.defaultBlockState(),18);
            level.setBlock(water.below(),Blocks.GRAVEL.defaultBlockState(),18);
            level.setBlock(shore.below(),Blocks.DIRT.defaultBlockState(),18);
            level.setBlock(water,clear,18);
            helper.assertTrue(DabbleGoal.isLip(level,shore),"raccoon can reach open shallows");
            helper.assertTrue(BedRefugeGoal.bedCell(level,water),"open gravel bed");
            level.setBlock(water,stairs,18);
            helper.assertTrue(level.getFluidState(water).isSource(),"stair still contains source water");
            helper.assertFalse(BedRefugeGoal.bedCell(level,water),"crayfish cannot hide inside a stair");
            helper.assertFalse(DabbleGoal.isLip(level,shore),"raccoon cannot reach inside a stair");
            level.setBlock(water,clear,18);
            level.setBlock(water.above(),Blocks.STONE.defaultBlockState(),18);
            helper.assertFalse(DabbleGoal.isLip(level,shore),"lid obstructs washing");
            helper.assertTrue(BedRefugeGoal.bedCell(level,water),"underwater bed still open");
            level.setBlock(water.above(),Blocks.AIR.defaultBlockState(),18);
            level.setBlock(water.below(),clear,18);
            helper.assertFalse(DabbleGoal.isLip(level,shore),"water is too deep");
        } finally {
            for(int i=0;i<cells.size();i++) level.setBlock(cells.get(i),prior.get(i),18);
        }
        helper.succeed();
    }

    @GameTest
    public void stockedMinnowsCanStartASchoolAndRespectTheCap(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(2,54,2));
        var fish=new ArrayList<Minnow>();
        try {
            level.setBlock(at,Blocks.WATER.defaultBlockState(),18);
            for(int i=0;i<=Minnow.SCHOOL_MAX;i++) {
                var member=SmallFaunaContent.MINNOW.create(level,EntitySpawnReason.NATURAL);
                fish.add(member);
                member.snapTo(Vec3.atBottomCenterOf(at).add(0,.3,0));
                member.setStocked(true);
                member.finalizeSpawn(level,level.getCurrentDifficultyAt(at),EntitySpawnReason.NATURAL,null);
                helper.assertTrue(level.addFreshEntity(member),"stocked fish added");
                helper.assertTrue(member.isFollower()==(i>0&&i<Minnow.SCHOOL_MAX),"stocked member "+i);
            }
            var leader=fish.getFirst();
            helper.assertTrue(leader.hasFollowers()&&!leader.canBeFollowed(),"school at cap");
            leader.startle(3,3);
            leader.alertSchool(3,3);
            helper.assertFalse(leader.hasFollowers(),"scattered school disbands");
            for(var member:fish) helper.assertTrue(member.scattering()&&member.school()==0,"scatter stays loose");
            var newcomer=SmallFaunaContent.MINNOW.create(level,EntitySpawnReason.NATURAL);
            fish.add(newcomer);
            newcomer.snapTo(Vec3.atBottomCenterOf(at).add(0,.3,0));
            newcomer.setStocked(true);
            newcomer.finalizeSpawn(level,level.getCurrentDifficultyAt(at),EntitySpawnReason.NATURAL,null);
            helper.assertFalse(newcomer.isFollower(),"a scattered fish cannot recruit a newcomer");
        } finally {
            for(var member:fish) member.discard();
            level.setBlock(at,Blocks.AIR.defaultBlockState(),18);
        }
        helper.succeed();
    }

    @GameTest
    public void minnowAlarmOverridesFormationOnTheSameTick(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,65,3));
        var prior=level.getBlockState(at);
        var fish=SmallFaunaContent.MINNOW.create(level,EntitySpawnReason.COMMAND);
        try {
            level.setBlock(at,Blocks.WATER.defaultBlockState(),18);
            fish.snapTo(Vec3.atBottomCenterOf(at).add(0,.3,0));
            fish.setNoAi(true);
            helper.assertTrue(level.addFreshEntity(fish),"minnow present");
            fish.tick();
            helper.assertTrue(fish.isInWater(),"minnow submerged");
            fish.tickCount=100+Math.floorMod(-fish.getId(),10);
            fish.behave();
            helper.assertTrue(fish.school()==.25F&&!fish.scattering(),"calm fish keeps its normal formation");
            fish.mind().told(null,fish.position().add(1,0,0));
            fish.tickCount+=10;
            fish.behave();
            helper.assertTrue(fish.scatterTicks()==0&&fish.flee()==1,"alarm starts the burst");
            for(int i=0;i<Minnow.SCATTER;i++) {
                helper.assertTrue(fish.school()==0,"no school turn during escape at "+i);
                fish.tickCount++;
                fish.behave();
            }
            helper.assertFalse(fish.scattering(),"escape finishes on time");
        } finally {
            fish.discard();
            level.setBlock(at,prior,18);
        }
        helper.succeed();
    }

    @GameTest
    public void startledMinnowCanSwimFromRest(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,65,3));
        var fish=SmallFaunaContent.MINNOW.create(level,EntitySpawnReason.COMMAND);
        var pool=BlockPos.betweenClosed(at.offset(-3,0,-3),at.offset(3,0,3));
        try {
            for(var pos:pool) level.setBlock(pos,Blocks.WATER.defaultBlockState(),18);
            for(int i=0;i<16;i++) {
                fish.snapTo(Vec3.atBottomCenterOf(at).add(0,.3,0));
                fish.setNoAi(true);
                fish.tick();
                fish.setNoAi(false);
                fish.getNavigation().stop();
                fish.setDeltaMovement(Vec3.ZERO);
                fish.setSpeed(0);
                double angle=i*Math.PI/8;
                fish.startle(fish.getX()-Math.cos(angle),fish.getZ()-Math.sin(angle));
                var burst=goal(fish,"BurstGoal");
                helper.assertTrue(burst.canUse(),"fish is in open water");
                burst.start();
                burst.tick();
                fish.getNavigation().tick();
                fish.getMoveControl().tick();
                helper.assertTrue(fish.getSpeed()>0||fish.getDeltaMovement().horizontalDistanceSqr()>0,
                        "panic must propel an idle minnow");
                var path=fish.getNavigation().getPath();
                helper.assertTrue(path!=null&&path.getEndNode()!=null,"escape path");
                var end=path.getEndNode().asBlockPos();
                helper.assertTrue((end.getX()-at.getX())*Math.cos(angle)+(end.getZ()-at.getZ())*Math.sin(angle)>0,
                        "escape path leads away from the threat");
                burst.stop();
                helper.assertTrue(fish.getNavigation().isDone(),"no stale target after escape");
                for(int tick=0;tick<Minnow.SCATTER;tick++) fish.scatterTick();
            }
        } finally {
            fish.discard();
            for(var pos:pool) level.setBlock(pos,Blocks.AIR.defaultBlockState(),18);
        }
        helper.succeed();
    }

    @GameTest
    public void reefSharkCanLeaveWaterloggedRoots(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,257,3));
        var foot=new BlockPos((at.getX()&~15)+8,at.getY(),(at.getZ()&~15)+8);
        var cells=java.util.List.of(foot,foot.west(),foot.west().above(),foot.east(2));
        var original=cells.stream().map(level::getBlockState).toList();
        var roots=Blocks.MANGROVE_ROOTS.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true);
        var shark=ReefSharkContent.type().create(level,EntitySpawnReason.COMMAND);
        try {
            level.setBlock(foot,roots,18);
            level.setBlock(foot.east(2),Blocks.WATER.defaultBlockState(),18);
            shark.setNoAi(true);
            shark.setSilent(true);
            shark.snapTo(Vec3.atBottomCenterOf(foot.above()));
            for(int test=0;test<4;test++) {
                if(test==1)level.setBlock(foot.west(),roots,18);
                if(test==2) {
                    level.setBlock(foot.west(),Blocks.WATER.defaultBlockState(),18);
                    level.setBlock(foot.west().above(),Blocks.STONE.defaultBlockState(),18);
                }
                if(test==3)level.setBlock(foot.west().above(),Blocks.AIR.defaultBlockState(),18);
                shark.setOnGround(true);
                shark.setDeltaMovement(Vec3.ZERO);
                shark.tickCount=10+test*20;
                shark.aiStep();
                var hop=shark.getDeltaMovement();
                helper.assertTrue(!shark.isInWater()&&shark.act()==ReefShark.Act.STRANDED,"dry on roots");
                helper.assertTrue(hop.x==(test==3?-.18:.18)&&hop.z==0&&hop.y==.3,"open bank "+test+" "+hop);
            }
        } finally {
            shark.discard();
            for(int i=0;i<cells.size();i++)level.setBlock(cells.get(i),original.get(i),18);
        }
        helper.succeed();
    }

    @GameTest
    public void reefPupOnlyHopsAfterDismount(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(3,264,3));
        var foot=new BlockPos((at.getX()&~15)+8,at.getY(),(at.getZ()&~15)+8);
        var cells=java.util.List.of(foot,foot.south(),foot.south().east(2));
        var original=cells.stream().map(level::getBlockState).toList();
        var shark=ReefSharkContent.type().create(level,EntitySpawnReason.COMMAND);
        var boat=net.minecraft.world.entity.EntityTypes.OAK_BOAT.create(level,EntitySpawnReason.COMMAND);
        try {
            level.setBlock(foot,Blocks.STONE.defaultBlockState(),18);
            level.setBlock(foot.south(),Blocks.STONE.defaultBlockState(),18);
            level.setBlock(foot.south().east(2),Blocks.WATER.defaultBlockState(),18);
            shark.setAge(-24000);
            shark.setNoAi(true);
            shark.setSilent(true);
            boat.snapTo(Vec3.atBottomCenterOf(foot.above()),0,0);
            shark.snapTo(boat.position());
            shark.setOnGround(true);
            helper.assertTrue(shark.startRiding(boat),"pup boards");
            shark.tickCount=10;
            shark.rideTick();
            helper.assertTrue(shark.getVehicle()==boat&&shark.onGround()&&!shark.isInWater(),"dry paused passenger");
            helper.assertTrue(shark.getDeltaMovement().lengthSqr()==0,"no hop in seat");
            shark.setYRot(0);
            shark.stopRiding();
            shark.move(net.minecraft.world.entity.MoverType.SELF,new Vec3(0,-.08,0));
            helper.assertTrue(shark.onGround()&&shark.blockPosition().equals(foot.south().above()),"landed on bar");
            shark.tickCount=30;
            shark.aiStep();
            helper.assertTrue(shark.getDeltaMovement().equals(new Vec3(.18,.3,0)),"hop resumes east");
        } finally {
            shark.discard();
            boat.discard();
            for(int i=0;i<cells.size();i++)level.setBlock(cells.get(i),original.get(i),18);
        }
        helper.succeed();
    }
}
