package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.levelgen.Heightmap;

/** R391. The duck of the prairie potholes.
 *
 *  THE SPAWN IS IN TWO LAYERS, as every animal here does it. The coarse layer is the biome's own spawn table
 *  ({@code prairie_potholes.json}), which is all vanilla's spawner can be told. The FINE layer is
 *  {@link org.realisticworldgen.fabric.mob.MobSpawns#atPothole} through {@link Duck#checkSpawnRules}: the water or wet
 *  shore of a pothole that holds water TODAY. R394's thaw lakes would carry ducks too, but nothing in the model yet
 *  tells a spawner where their water is, so the thermokarst's table does not list the bird rather than list one that
 *  could never be placed.
 *
 *  NO_RESTRICTIONS placement over the MOTION_BLOCKING heightmap, because that heightmap stops at the water's surface
 *  and a duck spawns ON the water; the fine rule is what keeps it off every other surface. */
public final class DuckContent {
    private DuckContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** Half a block across and seven tenths tall with its head up: a mallard is a small bird next to a player. A creature,
     *  so a raft on a pond is not despawned out from under a player watching it. */
    public static final EntityType<Duck> DUCK=EntityType.Builder.of(Duck::new,MobCategory.CREATURE)
            .sized(.5F,.7F).eyeHeight(.62F).clientTrackingRange(10)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("duck")));
    public static final Item DUCK_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("duck_spawn_egg"))).spawns(DUCK).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("duck"),DUCK);
        Registry.register(BuiltInRegistries.ITEM,id("duck_spawn_egg"),DUCK_SPAWN_EGG);
        SpawnPlacements.register(DUCK,SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,Duck::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(DUCK_SPAWN_EGG));
    }
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(DUCK,Duck.createAttributes());
    }
}
