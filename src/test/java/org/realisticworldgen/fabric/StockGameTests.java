package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.dispenser.DispenseBehaviorIds;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import org.realisticworldgen.fabric.fauna.StarMoleContent;
import org.realisticworldgen.fabric.fauna.Newt;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock;
import org.realisticworldgen.fabric.mob.LandStock;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Uses the actual Fabric registry, level entity query and save mixins. Run with stockGameTest. */
public class StockGameTests {
    @GameTest
    public void keepVanillaIceCaveSpawns(GameTestHelper helper) {
        var level=helper.getLevel();
        var caves=level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.ICE_CAVES).value();
        var spawns=EnvironmentAttributes.NATURAL_MOB_SPAWNS;
        var settings=caves.getAttributes().applyModifier(spawns,spawns.defaultValue());
        var monsters=settings.getMobsToSpawn(MobCategory.MONSTER).unwrap();
        for(var type:List.of(EntityTypes.STRAY,EntityTypes.FROSTBITE)) {
            check(monsters.stream().anyMatch(entry->entry.value().type()==type),"missing ice cave monster "+type);
        }
        // A broad Overworld selector may include this biome. A cave floor must not act as a wet bank.
        var at=helper.absolutePos(new BlockPos(1,2,1));
        level.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());
        for(var floor:List.of(Blocks.PACKED_ICE,Blocks.CALCITE)) {
            level.setBlockAndUpdate(at.below(),floor.defaultBlockState());
            check(!SpawnPlacements.checkSpawnRules(StarMoleContent.TYPE,level,EntitySpawnReason.NATURAL,
                    at,level.getRandom()),"star-nosed mole on "+floor);
        }
        helper.succeed();
    }

    @GameTest
    public void spawnEggsHaveEntityAndDispenserBehavior(GameTestHelper helper) {
        int count=0;
        for(var item:BuiltInRegistries.ITEM) {
            if(!(item instanceof SpawnEggItem))continue;
            var id=BuiltInRegistries.ITEM.getKey(item);
            if(!RealisticWorldgen.ID.equals(id.getNamespace()))continue;
            var egg=item.getDefaultInstance();
            var data=egg.get(DataComponents.ENTITY_DATA);
            check(data!=null&&BuiltInRegistries.ENTITY_TYPE.getKey(data.type()).getNamespace().equals(RealisticWorldgen.ID),
                    "missing wildlife entity for "+id);
            var behavior=egg.get(DataComponents.DISPENSE_BEHAVIOR);
            check(behavior!=null&&behavior.is(DispenseBehaviorIds.SPAWN_EGG),"missing egg dispenser behavior for "+id);
            count++;
        }
        check(count>0,"no wildlife eggs registered");
        check(SpawnEggItem.spawnsEntity(BrownBearContent.BLACK_BEAR_SPAWN_EGG.getDefaultInstance(),BrownBearContent.BLACK_BEAR),
                "black bear egg");
        check(SpawnEggItem.spawnsEntity(BrownBearContent.BROWN_BEAR_SPAWN_EGG.getDefaultInstance(),BrownBearContent.BROWN_BEAR),
                "brown bear egg");
        helper.succeed();
    }

    @GameTest
    public void emperorGroupsOnOceanIce(GameTestHelper helper) {
        var registry=helper.getLevel().registryAccess().lookupOrThrow(Registries.BIOME);
        var spawns=EnvironmentAttributes.NATURAL_MOB_SPAWNS;
        for(var key:List.of(Biomes.FROZEN_OCEAN,Biomes.DEEP_FROZEN_OCEAN)) {
            var settings=registry.getOrThrow(key).value().getAttributes().applyModifier(spawns,spawns.defaultValue());
            var entries=settings.getMobsToSpawn(MobCategory.CREATURE).unwrap().stream()
                    .filter(entry->entry.value().type()==PenguinContent.EMPEROR_PENGUIN).toList();
            check(entries.size()==1,"one emperor entry in "+key);
            var entry=entries.getFirst();
            var group=entry.value().count();
            check(entry.weight()==10&&group.minInclusive()==8&&group.maxInclusive()==10,"emperor group in "+key);
        }
        helper.succeed();
    }

    @GameTest
    public void chargeLiveAnimalsOnceAcrossScanBoundaries(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(1,2,1));
        for(String id:List.of("minnow","flamingo","herring","canary","dipper")) {
            var row=SmallFaunaStock.byId(id);
            var owned=new ArrayList<Entity>();
            for(int n=0;n<row.most;n++) {
                var animal=row.type().create(level,EntitySpawnReason.NATURAL);
                SmallFaunaStock.prepare(animal,at.getX()+.5,at.getY(),at.getZ()+.5,0);
                check(level.addFreshEntity(animal),id+" placement");
                owned.add(animal);
            }
            for(int distance:new int[]{0,32,33,40,48,49,63,66}) {
                var here=at.offset(distance,0,0);
                var counts=SmallFaunaStock.count(level,here,owned);
                check(counts.ofType(row)==row.most&&counts.ofPool(row.pool)==row.most,id+" at "+distance);
                var stranger=SmallFaunaStock.count(level,here);
                check(stranger.ofType(row)==(distance<=row.countRadius()?row.most:0),id+" species radius");
                check(stranger.ofPool(row.pool)==(distance<=row.pool.radius?row.most:0),id+" pool radius");
            }
            owned.getFirst().discard();
            check(SmallFaunaStock.count(level,at,owned).ofType(row)==row.most-1,id+" removal");
            owned.forEach(Entity::discard);
        }
        helper.succeed();
    }

    @GameTest
    public void countNewtsOnceButChargeTheRightSide(GameTestHelper helper) {
        var level=helper.getLevel();
        var at=helper.absolutePos(new BlockPos(1,2,1));
        var row=SmallFaunaStock.byId("newt");
        var eft=SmallFaunaStock.byId("newt_eft");
        var animal=(Newt)row.type().create(level,EntitySpawnReason.NATURAL);
        SmallFaunaStock.prepare(animal,at.getX()+.5,at.getY(),at.getZ()+.5,0);
        animal.setStage(Newt.Stage.EFT);
        check(level.addFreshEntity(animal),"newt placement");
        var counts=SmallFaunaStock.count(level,at,List.of(animal));
        check(counts.ofSide(eft)==1&&counts.ofSide(row)==0&&counts.waAmbient()==1,"eft budget");
        animal.setStage(Newt.Stage.ADULT);
        counts=SmallFaunaStock.count(level,at,List.of(animal));
        check(counts.ofSide(eft)==0&&counts.ofSide(row)==1&&counts.ofType(eft)==1,"adult budget");
        animal.discard();
        helper.succeed();
    }

    @GameTest
    public void leaveCategoryRoomForVanilla(GameTestHelper helper) {
        var counts=new SmallFaunaStock.Counts(Map.of(),Map.of(),13,new int[2],11);
        var turtle=SmallFaunaStock.byId("painted_turtle");
        var lizard=SmallFaunaStock.byId("lizard");
        check(counts.room(turtle,false)==1,"13 water ambient only leave one opening");
        check(counts.room(lizard,false)==1,"11 ambient only leave one opening");
        check(counts.room(turtle,true)==turtle.atOnce,"explicit stock command");
        var full=new SmallFaunaStock.Counts(Map.of(),Map.of(),14,new int[2],12);
        check(full.room(turtle,false)==0&&full.room(lizard,false)==0,"category full");
        check(full.room(SmallFaunaStock.byId("canary"),false)==1,"MISC still has room");
        helper.succeed();
    }

    @GameTest
    public void onlyTemporaryAnimalsSkipSaving(GameTestHelper helper) {
        var level=helper.getLevel();
        for(var row:LandStock.rows()) {
            if(!LandStock.live(row))continue;
            var e=row.type().get().create(level,EntitySpawnReason.NATURAL);
            e.addTag(LandStock.TAG);
            check(!e.shouldBeSaved(),row.name()+" stocked");
        }
        for(var row:SmallFaunaStock.TABLE) {
            if(!row.filled())continue;
            var e=row.type().create(level,EntitySpawnReason.NATURAL);
            SmallFaunaStock.prepare(e,0,0,0,0);
            check(!e.shouldBeSaved(),row.id+" stocked");
        }
        var shark=SmallFaunaStock.byId("reef_shark").type();
        for(var reason:List.of(EntitySpawnReason.SPAWN_ITEM_USE,EntitySpawnReason.BREEDING,EntitySpawnReason.LOAD)) {
            check(shark.create(level,reason).shouldBeSaved(),"shark "+reason);
            check(CrayfishContent.CRAYFISH.create(level,reason).shouldBeSaved(),"crayfish "+reason);
        }
        var named=(Mob)shark.create(level,EntitySpawnReason.NATURAL);
        SmallFaunaStock.prepare(named,0,0,0,0);
        named.setCustomName(Component.literal("Fin"));
        check(named.shouldBeSaved(),"named shark");
        var cray=CrayfishContent.CRAYFISH.create(level,EntitySpawnReason.NATURAL);
        cray.markStocked();
        check(!cray.shouldBeSaved(),"stocked crayfish");
        cray.setFromBucket(true);
        check(cray.shouldBeSaved(),"bucketed crayfish");
        helper.succeed();
    }

    private static void check(boolean passed,String detail) {
        if(!passed)throw new AssertionError(detail);
    }
}
