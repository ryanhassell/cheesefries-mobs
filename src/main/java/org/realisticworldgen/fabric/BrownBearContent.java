package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.biome.v1.ModificationPhase;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.util.random.WeightedList;
import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.util.valueproviders.WeightedListInt;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.entity.EntityDimensions;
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

/** R304, R302. The brown bear, what it drops, and what the fat is for.
 *
 *  <h2>The spawn is in two layers, as R202 asks</h2>
 *  The coarse layer is {@link #WOODS}, which is all vanilla's spawner machinery can be told: the taigas, the old-growth
 *  pine and spruce, the groves, the windswept forest and the temperate forests. The FINE layer, and the real rule, is
 *  {@link org.realisticworldgen.fabric.mob.MobSpawns#bearCountryColumn} through {@link BrownBear#checkSpawnRules}:
 *  unfrozen, cool-to-temperate, wooded land read from the planet model at the column. The census measures the second,
 *  because the first is a list of names and the second is the world.
 *
 *  <h2>What it is worth (R302)</h2>
 *  <ul>
 *  <li>BEAR HIDE. One from an adult, none from a cub. It is the animal's own material and it is the thing a player
 *      takes home to prove it.</li>
 *  <li>BEAR FAT, one to five pieces according to how fat the bear was -- and how fat a bear is depends on the season,
 *      so WHEN you hunt one is a real decision. Raw fat is not food.</li>
 *  <li>RENDERED BEAR FAT, smelted from the raw, and this is the USE. It burns for {@link BearDenContent#RENDERED_BURN} ticks -- four
 *      and a half items to a piece, better than coal and second only to a lava bucket and a coal block. A player who
 *      finds a river with bears on it in autumn comes away with a furnace fuel nothing else on the surface matches, and
 *      that is worth the walk and the risk, which is exactly what R302 asks an animal to be worth.</li>
 *  </ul> */
public final class BrownBearContent {
    private BrownBearContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** Vanilla soil and stone a bear recognises as shelter. */
    public static final TagKey<Block> DEN_FLOOR=org.realisticworldgen.fabric.mob.DenGoal.DEN_FLOOR;

    /** R304, R334. A metre and a third at the hump on all fours. The BOX is under a block wide, as a cow's is, and the
     *  model is longer than it is, as a cow's is: a block and a half across needed a two-block gap between every pair of
     *  trunks in the wood it lives in, and measured on a server (BehaviourSmoke) the old bear could not walk out of the
     *  patch of wood it was put down in. A creature, because a bear holds a range and must not be despawned out from
     *  under a player who is following it; tracked far, because most of what it does is worth watching from a distance
     *  you would want to keep anyway. */
    public static final EntityType<BrownBear> BROWN_BEAR=EntityType.Builder.of(BrownBear::new,MobCategory.CREATURE)
            .sized(.95F,1.35F).eyeHeight(1.0F).clientTrackingRange(12)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("brown_bear")));
    public static final EntityType<BrownBear> BLACK_BEAR=EntityType.Builder.of(BrownBear::new,MobCategory.CREATURE)
            .sized(.95F,1.25F).eyeHeight(.95F).clientTrackingRange(12)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("black_bear")));
    public static final Item BLACK_BEAR_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("black_bear_spawn_egg"))).spawns(BLACK_BEAR).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** A cub: half the animal, and the reason the widest of R304's three guard distances exists. */
    public static final EntityDimensions CUB_SIZE=EntityDimensions.scalable(.75F,.7F).withEyeHeight(.6F);

    public static final Item BROWN_BEAR_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("brown_bear_spawn_egg"))).spawns(BROWN_BEAR).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** Bears are FEW. A bear holds a range of several hundred blocks and a wood with a dozen of them in it would be a
     *  wood with no bears in it, because meeting one would stop meaning anything. */
    static final int WEIGHT=3;

    /** One adult alone (40%), with one cub (40%) or with twins (20%). Each member needs its own valid spawn. */
    public static final IntProvider NATURAL_GROUP=new WeightedListInt(WeightedList.<IntProvider>builder()
            .add(ConstantInt.of(1),2).add(ConstantInt.of(2),2).add(ConstantInt.of(3),1).build());

    /** The coarse filter: the biomes a bear can be rolled in at all. */
    static final java.util.List<ResourceKey<Biome>> WOODS=java.util.List.of(
            Biomes.TAIGA,Biomes.SNOWY_TAIGA,Biomes.OLD_GROWTH_PINE_TAIGA,Biomes.OLD_GROWTH_SPRUCE_TAIGA,
            Biomes.GROVE,Biomes.WINDSWEPT_FOREST,Biomes.FOREST,Biomes.BIRCH_FOREST,Biomes.OLD_GROWTH_BIRCH_FOREST,
            Biomes.DARK_FOREST,Biomes.WOODED_BADLANDS);

    static void register() {
        BearDenContent.register();
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("brown_bear"),BROWN_BEAR);
        Registry.register(BuiltInRegistries.ITEM,id("brown_bear_spawn_egg"),BROWN_BEAR_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("black_bear"),BLACK_BEAR);
        Registry.register(BuiltInRegistries.ITEM,id("black_bear_spawn_egg"),BLACK_BEAR_SPAWN_EGG);
        SpawnPlacements.register(BLACK_BEAR,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                BrownBear::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(BLACK_BEAR_SPAWN_EGG));
        // Written here rather than left to Fabric's mob builder so the in-memory tests, which have no mixins, register
        // the same way the game does.
        SpawnPlacements.register(BROWN_BEAR,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                BrownBear::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(BROWN_BEAR_SPAWN_EGG));
    }
    /** The biome modification needs Fabric's mixins, so the initializer registers it separately. */
    public static void registerSpawns() {
        BiomeModifications.create(id("black_bear")).add(ModificationPhase.ADDITIONS,BiomeSelectors.includeByKey(
                Biomes.FOREST,Biomes.BIRCH_FOREST,Biomes.OLD_GROWTH_BIRCH_FOREST,Biomes.DARK_FOREST,
                Biomes.TAIGA,Biomes.OLD_GROWTH_PINE_TAIGA),ctx->ctx.getMobSpawnSettings().addSpawn(
                        MobCategory.CREATURE,new MobSpawnSettings.SpawnerData(BLACK_BEAR,NATURAL_GROUP),2));
        BiomeModifications.create(id("brown_bear")).add(ModificationPhase.ADDITIONS,BiomeSelectors.includeByKey(WOODS),
                ctx->ctx.getMobSpawnSettings().addSpawn(MobCategory.CREATURE,spawnerData(),WEIGHT));
    }
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(BLACK_BEAR,BrownBear.createAttributes());
        FabricDefaultAttributeRegistry.register(BROWN_BEAR,BrownBear.createAttributes());
    }
    /** Named so a test can hold the spawner entry the biome list gives without loading the biome registry. */
    public static MobSpawnSettings.SpawnerData spawnerData() {
        return new MobSpawnSettings.SpawnerData(BROWN_BEAR,NATURAL_GROUP);
    }
}
