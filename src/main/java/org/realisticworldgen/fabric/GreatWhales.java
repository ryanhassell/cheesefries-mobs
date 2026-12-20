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

import java.util.List;

/** R319, R333. The two whales of the open sea, and the fall one of them leaves.
 *
 *  THEY ARE REGISTERED TOGETHER BECAUSE THEY ARE ONE STORY, the same way the walrus and the narwhal are in
 *  {@link PackIceLife}: R333's pod "harries a whale (R319)", so the orca's water and the great whale's road have to
 *  overlap at the cold end or the seam is a promise nobody can keep. Two content classes would be two copies of the
 *  biome lists and two chances for that overlap to drift apart.
 *
 *  <h2>Two layers of spawning (R202)</h2>
 *  The coarse layer is vanilla's ocean biomes, which is where the engine may try; the fine layer is each animal's own
 *  {@code checkSpawnRules}, which asks the planet model whether this particular column is what the requirement
 *  describes -- {@link org.realisticworldgen.planet.WhaleRoads#road} for the whale and {@code orcaWater} for the pod.
 *  A great whale takes the whole run of ocean from cold to warm because crossing it is what the animal DOES; the pod
 *  takes the cold end of it only.
 *
 *  <h2>How many</h2>
 *  A great whale comes down in ONES AND TWOS -- a cow and a calf -- because a rorqual is not a herd animal and because
 *  fourteen blocks of animal six at a time would be absurd. A pod comes down as a POD, three to five, since every
 *  behaviour R333 names needs more than one animal to exist at all. Both weights are low: the ocean is enormous, and
 *  what makes seeing a whale mean something is that most of the sea has none in it. */
public final class GreatWhales {
    private GreatWhales() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** R319. FOURTEEN BLOCKS OF ANIMAL: far and away the largest thing this mod has drawn, and larger than anything
     *  vanilla has except the dragon. The box is a little under the model, as every swimming animal's in this mod is,
     *  so that a whale can pass through a strait its skin would not fit; what a player judges its size by is the body
     *  they can see, and the body is honest. Tracked at long range, because the SPOUT is the point and a spout nobody
     *  can see from a boat is not a spout. */
    public static final EntityType<Whale> WHALE=EntityType.Builder.of(Whale::new,MobCategory.WATER_CREATURE)
            .sized(3.4F,3.4F).eyeHeight(2.4F).clientTrackingRange(16)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("whale")));
    public static final Item WHALE_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("whale_spawn_egg"))).spawns(WHALE).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** R333. Eight metres, and built like a torpedo with a sail on it. */
    public static final EntityType<Orca> ORCA=EntityType.Builder.of(Orca::new,MobCategory.WATER_CREATURE)
            .sized(1.9F,1.9F).eyeHeight(1.25F).clientTrackingRange(14)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("orca")));
    public static final Item ORCA_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("orca_spawn_egg"))).spawns(ORCA).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** The whole run of ocean a great whale crosses, cold to warm: the coarse gate, refined by the road rule. */
    static final List<ResourceKey<Biome>> OPEN_SEA=List.of(
            Biomes.OCEAN,Biomes.DEEP_OCEAN,Biomes.COLD_OCEAN,Biomes.DEEP_COLD_OCEAN,
            Biomes.LUKEWARM_OCEAN,Biomes.DEEP_LUKEWARM_OCEAN,Biomes.WARM_OCEAN,
            Biomes.FROZEN_OCEAN,Biomes.DEEP_FROZEN_OCEAN);
    /** The cold end of it, which is a pod's water. */
    static final List<ResourceKey<Biome>> COLD_SEA=List.of(
            Biomes.COLD_OCEAN,Biomes.DEEP_COLD_OCEAN,Biomes.FROZEN_OCEAN,Biomes.DEEP_FROZEN_OCEAN,
            Biomes.OCEAN,Biomes.DEEP_OCEAN);

    static final int WHALE_WEIGHT=2,WHALE_LEAST=1,WHALE_MOST=2;
    static final int ORCA_WEIGHT=5,ORCA_LEAST=3,ORCA_MOST=5;

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("whale"),WHALE);
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("orca"),ORCA);
        Registry.register(BuiltInRegistries.ITEM,id("whale_spawn_egg"),WHALE_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("orca_spawn_egg"),ORCA_SPAWN_EGG);
        // IN_WATER, and the depth is the animal's own business: a whale placed anywhere in a deep column is swimming a
        // second later, and asking vanilla's ground placement about a spot forty metres under the sea asks it a
        // question about air -- the same reasoning the giant isopod is placed by.
        SpawnPlacements.register(WHALE,SpawnPlacementTypes.IN_WATER,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Whale::checkSpawnRules);
        SpawnPlacements.register(ORCA,SpawnPlacementTypes.IN_WATER,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Orca::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->{
            entries.accept(WHALE_SPAWN_EGG);entries.accept(ORCA_SPAWN_EGG);
        });
    }
    public static void registerSpawns() {
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(OPEN_SEA),MobCategory.WATER_CREATURE,WHALE,
                WHALE_WEIGHT,WHALE_LEAST,WHALE_MOST);
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(COLD_SEA),MobCategory.WATER_CREATURE,ORCA,
                ORCA_WEIGHT,ORCA_LEAST,ORCA_MOST);
    }
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(WHALE,Whale.createAttributes());
        FabricDefaultAttributeRegistry.register(ORCA,Orca.createAttributes());
    }
}
