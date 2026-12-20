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
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.levelgen.Heightmap;

/** R314. The heron of the shallow fresh and brackish margins.
 *
 *  THE SPAWN IS IN TWO LAYERS, as R202 asks and as every animal here does it. The coarse layer is the biome list below,
 *  which is all vanilla's spawner machinery can be told: the river, the swamp, the mangrove and the beach, and nothing
 *  else. The FINE layer, and the real rule, is {@link org.realisticworldgen.fabric.mob.MobSpawns#freshMarginColumn}
 *  through {@link Heron#checkSpawnRules}: a river's own bank, a lake's edge, a reed bed or an estuary flat, read from
 *  the planet model at the column. That distinction is not pedantry. Vanilla's river biome is every river there is,
 *  from a torrent falling down a mountain to a tidal reach, and a heron lives on one of those; the model knows which
 *  column is which and the biome does not.
 *
 *  A LAKE IN THE MIDDLE OF A FOREST IS THE ONE THING THIS MISSES, and it is worth writing down rather than hiding: the
 *  biome source gives such a shore its surrounding ecoregion's biome, which is not in the list, so no heron is rolled
 *  there. Most lakes in this world sit on the drainage network and carry a river biome at their outlet, so most are
 *  reached; a closed lake in a forest is not. Widening the list to every land biome would put the coarse layer beyond
 *  any honest description of where a heron lives, so the narrower list stands and the gap is named. */
public final class HeronContent {
    private HeronContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** R314. A metre and a half to the top of the head and two thirds of a block across: a big bird, and meant to be.
     *  A creature, because a heron holds a station on a reach of river for as long as a player is anywhere near and
     *  must not be despawned out from under him halfway through a meal. Tracked far, because the whole animal is a
     *  thing you watch from the far bank. */
    public static final EntityType<Heron> HERON=EntityType.Builder.of(Heron::new,MobCategory.CREATURE)
            .sized(.7F,1.5F).eyeHeight(1.35F).clientTrackingRange(12)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("heron")));
    public static final Item HERON_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("heron_spawn_egg"))).spawns(HERON).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** ONES AND TWOS, and rarely. A heron holds a territory along a reach of water and does not flock to feed; the
     *  colony is at the roost, at night, and it is built by the birds flying to one another rather than by the spawner
     *  putting a dozen of them down together. */
    static final int WEIGHT=6,LEAST=1,MOST=2;
    /** The coarse filter: the biomes a heron can be rolled in at all. */
    static final java.util.List<ResourceKey<Biome>> MARGINS=RiverWaterClasses.withClasses(java.util.List.of(
            Biomes.RIVER,Biomes.FROZEN_RIVER,Biomes.SWAMP,Biomes.MANGROVE_SWAMP,Biomes.BEACH));
    // R391's prairie potholes are NOT in that list, and do not need to be: the mod's own biome carries the heron in its
    // own spawn table (prairie_potholes.json), and the fine rule -- MobSpawns.atFreshMargin -- now asks for a pothole's
    // water by name, because the model's water field has never heard of a pond the generator cut after the surface pass.

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("heron"),HERON);
        Registry.register(BuiltInRegistries.ITEM,id("heron_spawn_egg"),HERON_SPAWN_EGG);
        // Written here rather than left to Fabric's mob builder so the in-memory tests, which have no mixins, register
        // the same way the game does. ON_GROUND, not IN_WATER: a heron stands in the shallows, it does not swim.
        SpawnPlacements.register(HERON,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Heron::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(HERON_SPAWN_EGG));
    }
    /** The biome half, through Fabric's biome modification, which reaches vanilla's biomes at data load and so is the
     *  initializer's and never WorldgenContent.register's. The frozen river is in the list and the fine rule refuses
     *  it, which is deliberate: the list is coarse by design and the model is what says no. */
    public static void registerSpawns() {
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(MARGINS),MobCategory.CREATURE,HERON,WEIGHT,LEAST,MOST);
    }
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(HERON,Heron.createAttributes());
    }
    /** Named so a test can hold the spawner entry the biome list gives without loading the biome registry. */
    public static MobSpawnSettings.SpawnerData spawnerData() {
        return new MobSpawnSettings.SpawnerData(HERON,net.minecraft.util.valueproviders.UniformInt.of(LEAST,MOST));
    }
}
