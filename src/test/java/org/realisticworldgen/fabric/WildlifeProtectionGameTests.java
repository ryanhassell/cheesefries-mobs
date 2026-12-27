package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import org.realisticworldgen.fabric.mob.NaturalSite;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.ProblemReporter;
import org.realisticworldgen.fabric.fauna.CanaryContent;
import org.realisticworldgen.fabric.fauna.DesertTortoiseContent;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.realisticworldgen.fabric.fauna.CaveColonyContent;
import org.realisticworldgen.fabric.fauna.OilbirdNest;
import org.realisticworldgen.fabric.fauna.Porcupine;
import org.realisticworldgen.fabric.fauna.PorcupineContent;
import org.realisticworldgen.fabric.bird.BirdContent;
import org.realisticworldgen.fabric.bird.BirdNestBlock;
import org.realisticworldgen.fabric.bird.BirdEggs;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.GameType;
import org.realisticworldgen.planet.WhaleFalls;
import org.realisticworldgen.fabric.wood.NutCacheBlock;
import org.realisticworldgen.fabric.wood.Wood;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;

public class WildlifeProtectionGameTests {
    @GameTest
    public void restoredCanaryNeedsItsOwnUninterruptedCleanAir(GameTestHelper h) {
        var cage=new ItemStack(CanaryContent.CAGED_CANARY);
        cage.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("Pip"));
        var healthy=cage.copy();
        CanaryService.setState(cage,CanaryAir.State.DOWN);
        var ops=h.getLevel().registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
        var saved=ItemStack.CODEC.encodeStart(ops,cage).getOrThrow();
        var restored=ItemStack.CODEC.parse(ops,saved).getOrThrow();
        h.assertTrue(ItemStack.matches(cage,restored),"DOWN and name survive serialization");

        var held=new CanaryService.HeldBirds();
        var pair=java.util.List.of(healthy,restored);
        int[] reads={0};
        java.util.function.Supplier<CanaryAir.Reading> clean=()->{reads[0]++;return CanaryAir.Reading.CLEAN;};
        h.assertTrue(!held.update(pair,clean),"first sample must not revive a saved bird or silence its neighbour");
        h.assertTrue(reads[0]==1,"one reading for two cages");
        held.update(pair,()->new CanaryAir.Reading(.01,0,false,false));
        h.assertTrue(CanaryService.stateOf(healthy)==CanaryAir.State.SILENT
                &&CanaryService.stateOf(restored)==CanaryAir.State.DOWN,"bad air interrupts recovery");
        for(int ticks=CanaryAir.EVERY;ticks<CanaryAir.RECOVER;ticks+=CanaryAir.EVERY) {
            held.update(pair,clean);
            h.assertTrue(CanaryService.stateOf(healthy)==CanaryAir.State.SINGING
                    &&CanaryService.stateOf(restored)==CanaryAir.State.DOWN,"separate recovery at "+ticks);
        }
        var late=ItemStack.CODEC.parse(ops,saved).getOrThrow();
        h.assertTrue(held.update(java.util.List.of(late,restored),clean),"recovered bird updates the inventory");
        h.assertTrue(ItemStack.matches(restored,healthy)&&ItemStack.matches(late,cage),"no transfer of recovery time");
        h.succeed();
    }
    @GameTest
    public void porcupineAcceptsRoomDuringTheRattle(GameTestHelper h) {
        var center=new BlockPos(5,2,3);
        for(int x=-5;x<=2;x++) for(int z=-1;z<=2;z++) h.setBlock(center.offset(x,-1,z),Blocks.STONE);
        var at=Vec3.atBottomCenterOf(h.absolutePos(center));
        var animal=PorcupineContent.TYPE.create(h.getLevel(),EntitySpawnReason.COMMAND);
        animal.snapTo(at);
        for(int i=0;i<2;i++) {animal.tickCount++;animal.aiStep();}
        h.assertTrue(animal.onGround(),"porcupine settled before the warning");
        var walker=h.makeMockPlayer(GameType.SURVIVAL);
        walker.snapTo(at.add(1,0,0));
        h.assertTrue(h.getLevel().addFreshEntity(walker),"survival walker added");
        for(int i=0;i<10&&animal.work()!=Porcupine.Work.RATTLE;i++) {
            animal.tickCount++;
            animal.getGoalSelector().tick();
        }
        h.assertTrue(animal.work()==Porcupine.Work.RATTLE,"the warning comes first");
        var health=walker.getHealth();
        walker.snapTo(at.add(1,0,2));
        for(int i=0;i<6;i++) {
            animal.tickCount++;
            animal.getGoalSelector().tick();
        }
        h.assertTrue(animal.work()==Porcupine.Work.RATTLE,"stepping across the warning is not backing away");
        walker.snapTo(at.add(2.125,0,0));
        for(int i=0;i<29;i++) {
            animal.tickCount++;
            animal.getGoalSelector().tick();
            h.assertFalse(animal.work()==Porcupine.Work.BACK,"no charge after a clear retreat");
        }
        h.assertTrue(animal.work()==Porcupine.Work.ESCAPE&&walker.getHealth()==health,"uses the opening to flee");
        animal.discard();
        h.succeed();
    }

    @GameTest
    public void savedLeadsSurviveGuestReplacementAndCaging(GameTestHelper h) {
        var level=h.getLevel();
        var holder=h.makeMockServerPlayerInLevel();
        holder.setGameMode(GameType.SURVIVAL);
        var guest=h.makeMockPlayer(GameType.SURVIVAL);
        var at=Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2,2,2)));
        holder.snapTo(at);
        guest.snapTo(at);
        var saved=TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);
        saved.child("leash").store("UUID",net.minecraft.core.UUIDUtil.CODEC,holder.getUUID());
        var tag=saved.buildResult();
        for(var type:java.util.List.of(CanaryContent.CANARY,DesertTortoiseContent.DESERT_TORTOISE,HerdContent.REINDEER)) {
            var animal=type.create(level,EntitySpawnReason.COMMAND);
            animal.snapTo(at.add(1,0,0));
            h.assertTrue(level.addFreshEntity(animal),"animal present");
            animal.readLeashData(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),tag));
            var pending=animal.getLeashData();
            h.assertTrue(pending!=null&&!animal.isLeashed(),"waiting for holder");
            for(var hand:InteractionHand.values()) {
                guest.setItemInHand(hand,new ItemStack(Items.LEAD,2));
                guest.interactOn(animal,hand,Vec3.ZERO);
                h.assertTrue(animal.getLeashData()==pending&&!animal.isLeashed()&&guest.getItemInHand(hand).getCount()==2,
                        "saved lead replaced or guest charged for "+type+" "+hand);
            }
            if(type==CanaryContent.CANARY) {
                guest.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(CanaryContent.CANARY_CAGE));
                for(int i=0;i<2;i++) guest.interactOn(animal,InteractionHand.MAIN_HAND,Vec3.ZERO);
                h.assertTrue(animal.isAlive()&&guest.getMainHandItem().is(CanaryContent.CANARY_CAGE),"bird still free");
            }
            Leashable.tickLeash(level,animal);
            h.assertTrue(animal.getLeashHolder()==holder,"saved holder restored");
            holder.interactOn(animal,InteractionHand.MAIN_HAND,Vec3.ZERO);
            h.assertFalse(animal.mayBeLeashed(),"normal release");
            guest.interactOn(animal,InteractionHand.OFF_HAND,Vec3.ZERO);
            h.assertTrue(animal.getLeashHolder()==guest&&guest.getOffhandItem().getCount()==1,"normal lead costs one");
            animal.discard();
        }
        h.succeed();
    }

    @GameTest
    public void mineralWallsAreNaturalButStoneworkProtectsBuilds(GameTestHelper h) {
        for(var rock:java.util.List.of(Blocks.GRANITE,Blocks.SANDSTONE,Blocks.IRON_ORE))
            h.assertTrue(NaturalSite.natural(rock.defaultBlockState()),"Natural rock rejected "+rock);
        for(var built:java.util.List.of(Blocks.POLISHED_GRANITE,Blocks.CUT_SANDSTONE,Blocks.STONE_BRICKS,
                Blocks.COBBLESTONE,Blocks.IRON_BLOCK))
            h.assertTrue(!NaturalSite.natural(built.defaultBlockState()),"Build left unprotected "+built);

        boolean paired=net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("cheesefries_worldgen");
        for(String path:java.util.List.of("gabbro","anorthosite","phosphorite","skarn",
                "gabbro_nickel_ore","anorthosite_titanium_ore","phosphorite_apatite_ore","skarn_tungsten_ore",
                "mica_schist","dolostone","dunite","rhyolite","granitic_pegmatite",
                "mica_schist_cobaltite_ore","mica_schist_graphite_ore","mica_schist_kyanite_ore",
                "dolostone_barite_ore","dolostone_celestine_ore","dolostone_rhodochrosite_ore","dolostone_pyrolusite_ore",
                "dunite_magnesite_ore","sandstone_zircon_ore","sandstone_monazite_ore",
                "granite_molybdenite_ore","granite_bismuthinite_ore","rhyolite_topaz_ore",
                "granitic_pegmatite_spodumene_ore","granitic_pegmatite_columbite_ore","granitic_pegmatite_tourmaline_ore")) {
            var rock=BuiltInRegistries.BLOCK.getOptional(Identifier.fromNamespaceAndPath("realistic_worldgen",path));
            h.assertTrue(rock.isPresent()==paired,"Unexpected mineral registration "+path);
            rock.ifPresent(block->h.assertTrue(NaturalSite.natural(block.defaultBlockState()),"Natural site blocked by "+path));
        }
        h.succeed();
    }

    @GameTest
    public void macawBanksUseOnlyRegisteredMinerals(GameTestHelper h) {
        var level=h.getLevel();
        var at=h.absolutePos(new BlockPos(3,86,3));
        var old=level.getBlockState(at);
        var registry=net.minecraft.core.registries.BuiltInRegistries.BLOCK;
        var id=net.minecraft.resources.Identifier.fromNamespaceAndPath("realistic_worldgen","laterite");
        try {
            level.setBlockAndUpdate(at,Blocks.STONE.defaultBlockState());
            h.assertTrue(org.realisticworldgen.fabric.fauna.MacawSites.faces(level,at).isEmpty(),
                    "checking ordinary rock must not initialize an absent mineral");
            level.setBlockAndUpdate(at,Blocks.CLAY.defaultBlockState());
            var clay=org.realisticworldgen.fabric.fauna.MacawSites.faces(level,at);
            h.assertTrue(!clay.isEmpty()&&clay.stream().noneMatch(site->site.laterite()),"clay remains available");
            var optional=registry.getValue(id);
            boolean paired=net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("cheesefries_worldgen");
            h.assertTrue((optional!=null&&optional!=Blocks.AIR)==paired,"laterite belongs only to Worldgen");
            if(paired) {
                level.setBlockAndUpdate(at,optional.defaultBlockState());
                var faces=org.realisticworldgen.fabric.fauna.MacawSites.faces(level,at);
                h.assertTrue(!faces.isEmpty()&&faces.stream().allMatch(site->site.laterite()),"exposed laterite accepted");
            }
        } finally {
            level.setBlockAndUpdate(at,old);
        }
        h.succeed();
    }

    @GameTest
    public void nestExchangeKeepsOneClutch(GameTestHelper h) {
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(2,78,3));
        var hit=new BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos),net.minecraft.core.Direction.UP,pos,false);
        var first=h.makeMockServerPlayerInLevel();
        var second=h.makeMockServerPlayerInLevel();
        first.setGameMode(GameType.SURVIVAL);
        second.setGameMode(GameType.SURVIVAL);
        first.snapTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(pos.north()));
        second.snapTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(pos.south()));
        var before=level.getBlockState(pos);
        var floor=level.getBlockState(pos.below());
        var one=BirdContent.BIRD_NEST.defaultBlockState().setValue(BirdNestBlock.KIND,BirdNestBlock.Kind.CUP)
                .setValue(BirdNestBlock.BUILT,BirdNestBlock.STAGES).setValue(BirdNestBlock.SPECIES,BirdEggs.Species.DUCK)
                .setValue(BirdNestBlock.EGGS,1).setValue(BirdNestBlock.HATCH,1);
        var two=BirdNestBlock.withEggs(one,2);
        var off=InteractionHand.OFF_HAND;
        var main=InteractionHand.MAIN_HAND;
        var eggs=BirdEggs.egg(BirdEggs.Species.DUCK);
        eggs.setCount(2);
        first.setItemInHand(off,eggs);
        try {
            level.setBlockAndUpdate(pos.below(),Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(pos,one);
            h.assertTrue(one.useItemOn(first.getMainHandItem(),level,first,main,hit)==InteractionResult.PASS,
                    "empty main hand must leave the nest for the offhand deposit");
            h.assertTrue(one.useItemOn(eggs,level,first,off,hit).consumesAction(),"offhand deposit accepted");
            h.assertTrue(level.getBlockState(pos)==two&&eggs.getCount()==1,"one item moved and hatch progress retained");
            h.assertTrue(one.useItemOn(eggs,level,first,off,hit)==InteractionResult.FAIL,"expired deposit rejected");
            h.assertTrue(eggs.getCount()==1&&level.getBlockState(pos)==two,"rejected deposit costs nothing");
            var wrong=BirdEggs.egg(BirdEggs.Species.HERON);
            first.setItemInHand(main,wrong);
            h.assertTrue(two.useItemOn(wrong,level,first,main,hit)==InteractionResult.FAIL,"incompatible egg rejected");
            h.assertTrue(wrong.getCount()==1&&level.getBlockState(pos)==two,"deposit never withdraws");
            second.setShiftKeyDown(true);
            h.assertTrue(two.useWithoutItem(level,second,hit).consumesAction(),"take the whole clutch");
            h.assertTrue(level.getBlockState(pos)==BirdNestBlock.withEggs(one,0),"last egg clears the crack stage");
            h.assertTrue(second.getInventory().countItem(BirdContent.BIRD_EGG)==2,"one clutch received");
            first.setItemInHand(main,net.minecraft.world.item.ItemStack.EMPTY);
            first.setItemInHand(off,net.minecraft.world.item.ItemStack.EMPTY);
            h.assertTrue(two.useWithoutItem(level,first,hit)==InteractionResult.FAIL,"stale second withdrawal denied");
            h.assertTrue(first.getInventory().countItem(BirdContent.BIRD_EGG)==0,"no duplicate payout");
        } finally {
            level.setBlockAndUpdate(pos,before);
            level.setBlockAndUpdate(pos.below(),floor);
        }
        h.succeed();
    }

    @GameTest
    public void oilbirdBroodSurvivesStaleHarvestAndHatch(GameTestHelper h) {
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(3,75,3));
        var player=h.makeMockServerPlayerInLevel();
        player.snapTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(pos.north()));
        var hit=new BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos),net.minecraft.core.Direction.UP,pos,false);
        var egg=CaveColonyContent.NEST.defaultBlockState();
        var chick=egg.setValue(OilbirdNest.STAGE,OilbirdNest.CHICK);
        var fledged=egg.setValue(OilbirdNest.STAGE,OilbirdNest.FLEDGED);
        var spent=egg.setValue(OilbirdNest.STAGE,OilbirdNest.SPENT);
        var floor=level.getBlockState(pos.below());
        var before=level.getBlockState(pos);
        try {
            level.setBlockAndUpdate(pos.below(),Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(pos,chick);
            chick.tick(level,pos,RandomSource.create(5));
            h.assertTrue(level.getBlockState(pos)==fledged,"chick fledged");
            h.assertTrue(fledged.useWithoutItem(level,player,hit).consumesAction(),"first harvest accepted");
            h.assertTrue(level.getBlockState(pos)==spent,"only one chance per brood");
            int paid=player.getInventory().countItem(CaveColonyContent.FAT);
            level.setBlockAndUpdate(pos,egg);
            h.assertFalse(fledged.useWithoutItem(level,player,hit).consumesAction(),"old click rejected");
            h.assertTrue(level.getBlockState(pos)==egg,"new egg protected against stale harvest");
            h.assertTrue(player.getInventory().countItem(CaveColonyContent.FAT)==paid,"no duplicate reward");
            chick.tick(level,pos,RandomSource.create(6));
            spent.tick(level,pos,RandomSource.create(7));
            h.assertTrue(level.getBlockState(pos)==egg,"late hatch and cleanup leave the egg intact");
        } finally {
            level.setBlockAndUpdate(pos,before);
            level.setBlockAndUpdate(pos.below(),floor);
        }
        h.succeed();
    }

    @GameTest
    public void cachePaysOnceAndRespectsGriefing(GameTestHelper h) {
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(3,26,3));
        var player=h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var hit=new BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos),net.minecraft.core.Direction.UP,pos,false);
        var area=new AABB(pos).inflate(1);
        var rules=level.getGameRules();
        boolean before=rules.get(GameRules.MOB_GRIEFING);
        var ground=level.getBlockState(pos.below());
        var initial=level.getBlockState(pos);
        var items=level.getEntitiesOfClass(ItemEntity.class,area);
        try {
            level.setBlockAndUpdate(pos.below(),Blocks.DIRT.defaultBlockState());
            rules.set(GameRules.MOB_GRIEFING,false,level.getServer());
            h.assertFalse(NutCacheBlock.bury(level,pos,Wood.Nut.ACORN),"disabled digging");
            h.assertTrue(level.getBlockState(pos)==initial,"protected site unchanged");
            rules.set(GameRules.MOB_GRIEFING,true,level.getServer());
            h.assertTrue(NutCacheBlock.bury(level,pos,Wood.Nut.ACORN),"buried oak cache");
            var cache=level.getBlockState(pos);
            h.assertFalse(NutCacheBlock.bury(level,pos,Wood.Nut.CONE),"occupied site");
            cache.useWithoutItem(level,player,hit);
            h.assertTrue(level.isEmptyBlock(pos),"cache collected");
            level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
            cache.useWithoutItem(level,player,hit);
            h.assertTrue(level.getBlockState(pos).is(Blocks.STONE),"stale click kept replacement");
            var drops=level.getEntitiesOfClass(ItemEntity.class,area,e->!items.contains(e));
            h.assertTrue(drops.size()==1&&drops.getFirst().getItem().is(Items.OAK_SAPLING)
                    &&drops.getFirst().getItem().getCount()==1,"exactly one oak sapling");
        } finally {
            rules.set(GameRules.MOB_GRIEFING,before,level.getServer());
            level.setBlockAndUpdate(pos,initial);
            level.setBlockAndUpdate(pos.below(),ground);
            level.getEntitiesOfClass(ItemEntity.class,area,e->!items.contains(e)).forEach(ItemEntity::discard);
        }
        h.succeed();
    }

    @GameTest
    public void anteaterFamilyTakesTwoNaturalSpawnSlots(GameTestHelper h) {
        var level=h.getLevel();
        var at=h.absolutePos(new BlockPos(3,32,3));
        var area=new net.minecraft.world.phys.AABB(at).inflate(3);
        var type=SavannaLife.GIANT_ANTEATER;
        var adult=type.create(level,EntitySpawnReason.NATURAL);
        var young=type.create(level,EntitySpawnReason.NATURAL);
        adult.snapTo(at,0,0);
        young.snapTo(at.east(),0,0);
        var difficulty=level.getCurrentDifficultyAt(at);
        var initial=level.getEntitiesOfClass(org.realisticworldgen.fabric.fauna.GiantAnteater.class,area);
        try {
            var group=adult.finalizeSpawn(level,difficulty,EntitySpawnReason.NATURAL,null);
            h.assertFalse(adult.isBaby(),"the first placement is the parent");
            h.assertTrue(level.addFreshEntity(adult),"first spawn admitted");
            young.finalizeSpawn(level,difficulty,EntitySpawnReason.NATURAL,group);
            h.assertTrue(young.isBaby(),"second placement is the pup");
            h.assertTrue(level.addFreshEntity(young),"second spawn admitted");
            var after=level.getEntitiesOfClass(org.realisticworldgen.fabric.fauna.GiantAnteater.class,area);
            h.assertTrue(after.size()==initial.size()+2&&after.contains(adult)&&after.contains(young),
                    "only the two admitted animals may enter the level");
        } finally {
            adult.discard();
            young.discard();
        }
        h.succeed();
    }

    @GameTest
    public void groundEggsFollowTheGriefingRule(GameTestHelper h) {
        var level=h.getLevel();
        var rules=level.getGameRules();
        boolean before=rules.get(GameRules.MOB_GRIEFING);
        var cow=EntityTypes.COW.create(level,EntitySpawnReason.COMMAND);
        var nest=BirdContent.BIRD_NEST.defaultBlockState().setValue(BirdNestBlock.EGGS,1);
        cow.snapTo(h.absolutePos(new BlockPos(3,2,3)),0,0);
        try {
            for(boolean allow:new boolean[]{true,false,true}) {
                rules.set(GameRules.MOB_GRIEFING,allow,level.getServer());
                for(var kind:new BirdNestBlock.Kind[]{BirdNestBlock.Kind.SCRAPE,
                        BirdNestBlock.Kind.MOUND,BirdNestBlock.Kind.CREVICE,BirdNestBlock.Kind.CUP}) {
                    var eggs=nest.setValue(BirdNestBlock.KIND,kind);
                    boolean expected=allow&&kind!=BirdNestBlock.Kind.CUP;
                    h.assertTrue(BirdNestBlock.crushes(eggs,level,cow)==expected,"trampling "+kind+" with griefing "+allow);
                }
            }
        } finally {
            rules.set(GameRules.MOB_GRIEFING,before,level.getServer());
            cow.discard();
        }
        h.succeed();
    }

    @GameTest
    public void whaleFallsRespectWaterloggedBuildsAndGriefing(GameTestHelper h) {
        var level=h.getLevel();
        var rules=level.getGameRules();
        boolean before=rules.get(GameRules.MOB_GRIEFING);
        var base=h.absolutePos(new BlockPos(3,2,3));
        var near=base.above();
        var top=base.above(2);
        var column=java.util.List.of(base,near,top,base.above(3));
        var prior=column.stream().map(level::getBlockState).toList();
        var water=Blocks.WATER.defaultBlockState();
        var slab=Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true);
        var box=new BoundingBox(base.getX(),base.getY(),base.getZ(),top.getX(),top.getY(),top.getZ());
        try {
            level.setBlock(base,Blocks.STONE.defaultBlockState(),18);
            for(var cell:column.subList(1,4)) level.setBlock(cell,water,18);
            rules.set(GameRules.MOB_GRIEFING,false,level.getServer());
            WhaleFallBlocks.sink(level,top,false);
            h.assertTrue(level.getBlockState(near)==water&&level.getBlockState(top)==water,"death leaves water intact");
            rules.set(GameRules.MOB_GRIEFING,true,level.getServer());
            level.setBlock(near,slab,18);
            WhaleFallBlocks.lay(level,base,0,1,WhaleFalls.Stage.FLESH,RandomSource.create(42),box);
            h.assertTrue(level.getBlockState(near)==slab,"waterlogged support remains");
            h.assertTrue(level.getBlockState(top)==water,"no unsupported upper skull");
            level.setBlock(near,water,18);
            WhaleFallBlocks.lay(level,base,0,1,WhaleFalls.Stage.FLESH,RandomSource.create(42),box);
            h.assertTrue(level.getBlockState(near).is(WhaleFallBlocks.WHALE_FALL)
                    &&level.getBlockState(top).is(WhaleFallBlocks.WHALE_FALL),"open water still admits both layers");
        } finally {
            rules.set(GameRules.MOB_GRIEFING,before,level.getServer());
            for(int i=0;i<column.size();i++) level.setBlock(column.get(i),prior.get(i),18);
        }
        h.succeed();
    }
}
