package org.realisticworldgen.fabric;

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
import net.minecraft.world.level.levelgen.Heightmap;

/** R331. The ibex of the crags, and the horn it drops.
 *
 *  The coarse gate is every biome the engine will try a mountain in, and it is deliberately wide, because the fine
 *  gate is the one that means anything: {@link org.realisticworldgen.fabric.mob.MobSpawns#onCrag} asks the planet
 *  model whether this column is broken ground standing above its own local treeline, and vanilla's biome list has no
 *  word for that. A windswept-hills biome in a warm country is not a crag and is refused there; a bare shoulder of a
 *  cold range that vanilla called a stony peak is one and is accepted.
 *
 *  SMALL GROUPS. Two to four, because R331's clash needs somebody to clash with and a lone ibex on a crag is an
 *  ornament -- the same argument R362 makes for a penguin needing somebody to steal a pebble from. */
public final class CragLife {
    private CragLife() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** R331. NARROW is the number that matters: under a block wide, which is what lets vanilla's own walk evaluator
     *  path it onto a shelf one block across -- the ledge the requirement is about. About a metre at the shoulder. */
    public static final EntityType<Ibex> IBEX=EntityType.Builder.of(Ibex::new,MobCategory.CREATURE)
            .sized(Ibex.WIDE,Ibex.TALL).eyeHeight(1.0F).clientTrackingRange(10)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("ibex")));
    public static final Item IBEX_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("ibex_spawn_egg"))).spawns(IBEX).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** R331, R302. The horn ({@link IbexHornItem}): a scraper that works salt off rock the way the animal's tongue
     *  does, and wears out doing it. */
    public static final Item IBEX_HORN=new IbexHornItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("ibex_horn")))
            .durability(IbexHornItem.USES));

    /** The coarse filter: the high and broken biomes. Wide on purpose -- the crag rule is what decides. */
    static final java.util.List<ResourceKey<Biome>> HIGH_COUNTRY=java.util.List.of(
            Biomes.STONY_PEAKS,Biomes.JAGGED_PEAKS,Biomes.FROZEN_PEAKS,Biomes.WINDSWEPT_HILLS,
            Biomes.WINDSWEPT_GRAVELLY_HILLS,Biomes.WINDSWEPT_FOREST,Biomes.SNOWY_SLOPES,Biomes.MEADOW,Biomes.GROVE);

    static final int WEIGHT=10,LEAST=2,MOST=4;

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("ibex"),IBEX);
        Registry.register(BuiltInRegistries.ITEM,id("ibex_spawn_egg"),IBEX_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("ibex_horn"),IBEX_HORN);
        SpawnPlacements.register(IBEX,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Ibex::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(IBEX_SPAWN_EGG));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS).register(entries->entries.accept(IBEX_HORN));
    }
    public static void registerSpawns() {
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(HIGH_COUNTRY),MobCategory.CREATURE,IBEX,WEIGHT,LEAST,MOST);
    }
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(IBEX,Ibex.createAttributes());
    }
}
