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
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.levelgen.Heightmap;

/** R289, R316. The life of the strand line: the shore crab and what it leaves, and the hermit crab and what it moves
 *  into.
 *
 *  SPAWNING IS CAUSAL (R202) IN TWO LAYERS, and the division matters. The biome list below is the coarse filter the
 *  engine needs to know which biomes to roll a crab in at all -- the shores the R227 rule hands out (vanilla's beach and
 *  stony shore keys), the mangrove and the swamp for the tidal wetlands. The RULE is
 *  {@link Crab#checkSpawnRules}, which reads the planet model's own shore field at the column, so a crab appears only
 *  where the model says the surf works the ground, and never on the stretches of vanilla beach biome the engine's own
 *  biome zoom leans onto ground the shore rule never claimed. The census measures the second layer, not the first. */
public final class ShoreLife {
    private ShoreLife() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** R289. A shore crab: nine tenths of a block across its legs and half a block to the top of its eyestalks, which is
     *  a large crab and is meant to be -- R302 asks for an animal a player can see and aim at from a few blocks away.
     *  A creature, so it spawns with the land animals and persists, and tracked close because it is small. */
    public static final EntityType<Crab> CRAB=EntityType.Builder.of(Crab::new,MobCategory.CREATURE)
            .sized(.9F,.5F).eyeHeight(.42F).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("crab")));
    public static final Item CRAB_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("crab_spawn_egg"))).spawns(CRAB).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** R289. Crab meat, raw and cooked. A coastal food that needs no farm: the cooked piece feeds as well as cooked cod
     *  and no better, so a shore is worth walking without being worth staying on. */
    public static final Item CRAB_MEAT=new Item(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("crab_meat")))
            .food(FoodRules.plain(2, .2F)));
    public static final Item COOKED_CRAB_MEAT=new Item(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("cooked_crab_meat")))
            .food(FoodRules.plain(5, .6F)));

    /** R316. A hermit crab: smaller than the shore crab and rather taller, because most of it is the shell it is
     *  carrying and the shell stands up off its back. A creature like the crab, so the two of them share a shore's
     *  creature cap rather than each getting one, and tracked close because it is small. */
    public static final EntityType<HermitCrab> HERMIT_CRAB=EntityType.Builder.of(HermitCrab::new,MobCategory.CREATURE)
            .sized(.7F,.6F).eyeHeight(.4F).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("hermit_crab")));
    public static final Item HERMIT_CRAB_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("hermit_crab_spawn_egg"))).spawns(HERMIT_CRAB).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** How many crabs a roll puts down, and the weight against the other creatures of a shore. Crabs are common on a
     *  shore but do not carpet it, and the strand is a thin strip, so the weight is modest and the group small. */
    static final int WEIGHT=12,LEAST=2,MOST=4;
    /** R316. Hermit crabs come in ones and twos rather than in a band, and less often than shore crabs: the queue a
     *  player is meant to find at a good shell forms because several crabs converge on it, not because a dozen of them
     *  were put down together. */
    static final int HERMIT_WEIGHT=9,HERMIT_LEAST=1,HERMIT_MOST=3;

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("crab"),CRAB);
        Registry.register(BuiltInRegistries.ITEM,id("crab_spawn_egg"),CRAB_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("crab_meat"),CRAB_MEAT);
        Registry.register(BuiltInRegistries.ITEM,id("cooked_crab_meat"),COOKED_CRAB_MEAT);
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("hermit_crab"),HERMIT_CRAB);
        Registry.register(BuiltInRegistries.ITEM,id("hermit_crab_spawn_egg"),HERMIT_CRAB_SPAWN_EGG);
        // Vanilla's own table, as Fabric's mob builder fills it; written here so the in-memory tests, which have no
        // mixins, register the same way the game does.
        SpawnPlacements.register(CRAB,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,Crab::checkSpawnRules);
        SpawnPlacements.register(HERMIT_CRAB,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                HermitCrab::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->{
            entries.accept(CRAB_SPAWN_EGG);entries.accept(HERMIT_CRAB_SPAWN_EGG);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(entries->{
            entries.accept(CRAB_MEAT);entries.accept(COOKED_CRAB_MEAT);
        });
    }

    /** The coarse filter: the biomes a crab can be rolled in at all. Added through Fabric's biome modification rather
     *  than by writing vanilla's biome files, because these are vanilla's biomes and this mod does not own them. */
    static void addSpawns() {
        BiomeModifications.addSpawn(
                BiomeSelectors.includeByKey(Biomes.BEACH,Biomes.STONY_SHORE,Biomes.MANGROVE_SWAMP,Biomes.SWAMP),
                MobCategory.CREATURE,CRAB,WEIGHT,LEAST,MOST);
        // R316. The same shores, and the same two-layer division: the list says which biomes may roll one, and
        // HermitCrab.checkSpawnRules -- the shared strand rule -- says which columns of them actually are the strand.
        BiomeModifications.addSpawn(
                BiomeSelectors.includeByKey(Biomes.BEACH,Biomes.STONY_SHORE,Biomes.MANGROVE_SWAMP,Biomes.SWAMP),
                MobCategory.CREATURE,HERMIT_CRAB,HERMIT_WEIGHT,HERMIT_LEAST,HERMIT_MOST);
    }
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(CRAB,Crab.createAttributes());
        FabricDefaultAttributeRegistry.register(HERMIT_CRAB,HermitCrab.createAttributes());
    }
    /** Named so a test can hold the spawner entry the biome list gives without loading the biome registry. */
    public static MobSpawnSettings.SpawnerData spawnerData() {
        return new MobSpawnSettings.SpawnerData(CRAB,net.minecraft.util.valueproviders.UniformInt.of(LEAST,MOST));
    }
}
