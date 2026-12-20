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
import net.minecraft.world.level.levelgen.Heightmap;

/** R318, R321. The two animals that work the termite mound savanna of R274, and what they leave in it.
 *
 *  They belong together and are registered together because the ground does. R274 builds the mounds; R318's
 *  mound-breaker opens them and its old burrows become shelter; R321's beetle rolls its ball across whatever ground it finds
 *  between them. A player who finds one of the three finds all three, and the rich earth of a mound's apron is
 *  deliberately ONE block shared with the beaver and the salmon (R302: where two animals of this mod meet, the meeting
 *  is written once). The beetle writes no block (FR-B1).
 *
 *  SPAWNING IS CAUSAL (R202) IN TWO LAYERS, as the shore's is. The biome list below is the coarse filter the engine
 *  needs to know which biomes to roll one in at all -- vanilla's savanna keys, which is where the R274 country is
 *  placed. The RULE is {@link MobSpawns#inMoundSavanna} and {@link MobSpawns#onGrazedGrassland}, which read the planet
 *  model's own fields at the column, so a pangolin appears where there are actually mounds for it to open rather than
 *  anywhere the engine's biome zoom happened to paint savanna. The census measures the second layer, not the first. */
public final class SavannaLife {
    private SavannaLife() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** R318. The mound-breaker: a metre and a quarter long over its back, and its box is as TALL as it is wide
     *  because the animal's whole answer to a threat is to become a ball. A box cut to the height of the walking
     *  animal is a box a curled one does not fit in, and the studio measures exactly that; the walking pose simply
     *  has headroom, which costs nothing. A creature, so it spawns with the land animals and persists; tracked at the
     *  ordinary range because it is a real animal and not a beetle. */
    public static final EntityType<Pangolin> PANGOLIN=EntityType.Builder.of(Pangolin::new,MobCategory.CREATURE)
            .sized(.90F,.85F).eyeHeight(.45F).clientTrackingRange(10)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("pangolin")));
    public static final Item PANGOLIN_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("pangolin_spawn_egg"))).spawns(PANGOLIN).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** TM-B1. The giant anteater: about .9 wide and .95 tall (a body about a sheep's, its tail as long again), young half that.
     *  Abroad by day at the termite mounds; it sips and takes nothing. A creature, tracked like the pangolin. Held on tm/anteater
     *  until it has a renderer (TM-I1). */
    public static final EntityType<org.realisticworldgen.fabric.fauna.GiantAnteater> GIANT_ANTEATER=
            EntityType.Builder.of(org.realisticworldgen.fabric.fauna.GiantAnteater::new,MobCategory.CREATURE)
            .sized(.90F,.95F).eyeHeight(.70F).clientTrackingRange(10)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("giant_anteater")));
    public static final Item GIANT_ANTEATER_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("giant_anteater_spawn_egg"))).spawns(GIANT_ANTEATER).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** R321, R302, FR-B1. The dung beetle, drawn over life size but SMALL (user 2026-10-27: "make it smaller too"): a
     *  body about {@link DungBeetle#BODY_BLOCKS} blocks long behind a ball {@link DungBeetle#BALL_BLOCKS} across, and a
     *  hitbox no wider than {@link DungBeetle#MAX_WIDTH}. It was .78 x .62. Tracked close because there may be several
     *  together. */
    public static final EntityType<DungBeetle> DUNG_BEETLE=EntityType.Builder.of(DungBeetle::new,MobCategory.CREATURE)
            .sized(.40F,.34F).eyeHeight(.20F).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("dung_beetle")));
    public static final Item BEETLE_SHELL=new Item(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("beetle_shell"))));
    public static final Item DUNG_BEETLE_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("dung_beetle_spawn_egg"))).spawns(DUNG_BEETLE).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** TM-M1, TERMITE-OVERHAUL 3A. THE TERMITE BODY: a baby bee's size (the bee is .55 by .5, a baby bee half that: .275 by .25, eye
     *  .15), a grown body with no age scale. {@code MISC}: {@code NaturalSpawner.createState} skips the category (javap, 26.3), so a
     *  body never takes a place in the animal cap, and nothing in vanilla's spawner rolls for it. NO SPAWN EGG: 3A.7 refuses any
     *  spawn not from a nest, and a nest item is how a creative player gets one. Tracked at 3 chunks (48 blocks) so none pops
     *  at the edge of sight. It has no renderer until TM-I2: a type with no renderer must not reach main (held on tm/termite). */
    public static final EntityType<org.realisticworldgen.fabric.fauna.Termite> TERMITE=
            EntityType.Builder.of(org.realisticworldgen.fabric.fauna.Termite::new,MobCategory.MISC)
            .sized(.275F,.25F).eyeHeight(.15F).clientTrackingRange(3)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("termite")));

    /** How many a roll puts down and the weight against the other creatures of a savanna. A pangolin is solitary and
     *  nocturnal, so it comes one at a time and not often; beetles come in twos and threes, as they always have (FR-B1 changes
     *  no spawn number). */
    static final int PANGOLIN_WEIGHT=6,PANGOLIN_LEAST=1,PANGOLIN_MOST=1;
    static final int BEETLE_WEIGHT=10,BEETLE_LEAST=2,BEETLE_MOST=4;
    /** TM-B1. The anteater's weight is the pangolin's, one at a time. */
    static final int ANTEATER_WEIGHT=6,ANTEATER_LEAST=1,ANTEATER_MOST=1;

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("pangolin"),PANGOLIN);
        Registry.register(BuiltInRegistries.ITEM,id("pangolin_spawn_egg"),PANGOLIN_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("giant_anteater"),GIANT_ANTEATER);
        Registry.register(BuiltInRegistries.ITEM,id("giant_anteater_spawn_egg"),GIANT_ANTEATER_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("dung_beetle"),DUNG_BEETLE);
        Registry.register(BuiltInRegistries.ITEM,id("dung_beetle_spawn_egg"),DUNG_BEETLE_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("beetle_shell"),BEETLE_SHELL);
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("termite"),TERMITE);
        // Vanilla's own table, as Fabric's mob builder fills it; written here so the in-memory tests, which have no
        // mixins, register the same way the game does.
        SpawnPlacements.register(PANGOLIN,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Pangolin::checkSpawnRules);
        SpawnPlacements.register(GIANT_ANTEATER,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                org.realisticworldgen.fabric.fauna.GiantAnteater::checkSpawnRules);
        SpawnPlacements.register(DUNG_BEETLE,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                DungBeetle::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS).register(entries->entries.accept(BEETLE_SHELL));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->{
            entries.accept(PANGOLIN_SPAWN_EGG);entries.accept(GIANT_ANTEATER_SPAWN_EGG);entries.accept(DUNG_BEETLE_SPAWN_EGG);
        });
    }

    /** The coarse filter: the biomes either animal can be rolled in at all. Added through Fabric's biome modification
     *  rather than by writing vanilla's biome files, because these are vanilla's biomes and this mod does not own them.
     *  R274 places the mounds INSIDE the existing hot dry grassland and savanna biomes rather than as a biome of its
     *  own, so this list is the same set of biome keys the mounds are placed in. */
    static void addSpawns() {
        BiomeModifications.addSpawn(
                BiomeSelectors.includeByKey(Biomes.SAVANNA,Biomes.SAVANNA_PLATEAU,Biomes.WINDSWEPT_SAVANNA),
                MobCategory.CREATURE,PANGOLIN,PANGOLIN_WEIGHT,PANGOLIN_LEAST,PANGOLIN_MOST);
        // TM-B1: the anteater is rolled in the same savanna biomes; the RULE is MobSpawns#inAnteaterCountry (a colony within 192).
        BiomeModifications.addSpawn(
                BiomeSelectors.includeByKey(Biomes.SAVANNA,Biomes.SAVANNA_PLATEAU,Biomes.WINDSWEPT_SAVANNA),
                MobCategory.CREATURE,GIANT_ANTEATER,ANTEATER_WEIGHT,ANTEATER_LEAST,ANTEATER_MOST);
        // The beetle is not tied to the mounds, so its list is wider: R321 says "grassland, savanna and anywhere
        // grazing animals" are, and vanilla's grazers stand in the plains as much as the savanna.
        BiomeModifications.addSpawn(
                BiomeSelectors.includeByKey(Biomes.SAVANNA,Biomes.SAVANNA_PLATEAU,Biomes.WINDSWEPT_SAVANNA,
                        Biomes.PLAINS,Biomes.SUNFLOWER_PLAINS),
                MobCategory.CREATURE,DUNG_BEETLE,BEETLE_WEIGHT,BEETLE_LEAST,BEETLE_MOST);
    }
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(PANGOLIN,Pangolin.createAttributes());
        FabricDefaultAttributeRegistry.register(GIANT_ANTEATER,org.realisticworldgen.fabric.fauna.GiantAnteater.createAttributes());
        FabricDefaultAttributeRegistry.register(DUNG_BEETLE,DungBeetle.createAttributes());
        FabricDefaultAttributeRegistry.register(TERMITE,org.realisticworldgen.fabric.fauna.Termite.createAttributes());
    }
}
