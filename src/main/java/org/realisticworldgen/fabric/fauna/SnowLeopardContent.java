package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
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
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.RealisticWorldgen;

import java.util.List;

/** BIG FAUNA BF-B3 (1.0, 1.4, 2.5). The snow leopard's entity type, spawn egg, registration, biome list and column rule. Called from
 *  {@link BigFaunaContent} (one line in each of {@code register()}, {@code registerAttributes()} and {@code registerSpawns()}).
 *
 *  <p>SPAWNING IS IN TWO LAYERS: the biome list below is the coarse filter (the ibex's own high country, so prey is always there), and the
 *  real rule is {@code MobSpawns.cragColumn}, read through {@link SnowLeopard#checkSpawnRules}. The land stock tops it up on the same
 *  rule ({@code LandStock} row "snow leopard", 2 / 1 / 1 / 1 / FAR). It is the size of an ocelot, so it takes a place in the land
 *  stock's own pool and none in the BIG one. */
public final class SnowLeopardContent {
    private SnowLeopardContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** .6 wide, .7 tall: an ocelot's own box (1.0). A creature, so it persists. */
    public static final EntityType<SnowLeopard> SNOW_LEOPARD=EntityType.Builder.of(SnowLeopard::new,MobCategory.CREATURE)
            .sized(SnowLeopard.WIDE,SnowLeopard.TALL).eyeHeight(SnowLeopard.EYES).clientTrackingRange(10)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("snow_leopard")));
    public static final Item SNOW_LEOPARD_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("snow_leopard_spawn_egg"))).spawns(SNOW_LEOPARD).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** The biome spawn: a lone cat (1), rare in the list; the land stock tops it up. */
    static final int WEIGHT=2,LEAST=1,MOST=1;
    /** The coarse filter: the ibex's high country (design 1.0, {@code CragLife}). */
    static final List<ResourceKey<Biome>> BIOMES=List.of(Biomes.STONY_PEAKS,Biomes.JAGGED_PEAKS,Biomes.FROZEN_PEAKS,Biomes.WINDSWEPT_HILLS,
            Biomes.WINDSWEPT_GRAVELLY_HILLS,Biomes.WINDSWEPT_FOREST,Biomes.SNOWY_SLOPES,Biomes.MEADOW,Biomes.GROVE);

    /** The land stock's row (1.0): most, at once, group min and max. */
    public static final int STOCK_MOST=2,STOCK_AT_ONCE=1,STOCK_GROUP_MIN=1,STOCK_GROUP_MAX=1;

    /** Called from {@link BigFaunaContent#register()}. */
    static void register() {
        // Idempotent (as the moose is): a test that boots the registries and then calls BigFaunaContent.register() must not hit the frozen registry.
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id("snow_leopard"))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("snow_leopard"),SNOW_LEOPARD);
        Registry.register(BuiltInRegistries.ITEM,id("snow_leopard_spawn_egg"),SNOW_LEOPARD_SPAWN_EGG);
        SpawnPlacements.register(SNOW_LEOPARD,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,SnowLeopard::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(SNOW_LEOPARD_SPAWN_EGG));
    }
    /** Called from {@link BigFaunaContent#registerAttributes()}. */
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(SNOW_LEOPARD,SnowLeopard.createAttributes());
    }
    /** Called from {@link BigFaunaContent#registerSpawns()} (the initializer only: Fabric's biome modification has no in-memory form). */
    static void registerSpawns() {
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(BIOMES),MobCategory.CREATURE,SNOW_LEOPARD,WEIGHT,LEAST,MOST);
    }
    /** Named so a test can hold the spawner entry the biome list gives without loading the biome registry. */
    public static MobSpawnSettings.SpawnerData spawnerData() {
        return new MobSpawnSettings.SpawnerData(SNOW_LEOPARD,net.minecraft.util.valueproviders.UniformInt.of(LEAST,MOST));
    }
}
