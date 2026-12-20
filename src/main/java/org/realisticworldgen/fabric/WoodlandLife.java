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
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.levelgen.Heightmap;

/** R306, R307. The two animals of the living wood: the woodpecker that makes the hollows and the squirrel that lives in
 *  them.
 *
 *  <h2>Two layers, as R202 asks</h2>
 *  The coarse layer is a biome list, which is all vanilla's spawner can be told; the real rule is the planet model's own
 *  stand, read through {@link org.realisticworldgen.fabric.mob.MobSpawns#inDeadWood} and
 *  {@link org.realisticworldgen.fabric.mob.MobSpawns#inNutWood} from {@link org.realisticworldgen.planet.TreeHollows}. A
 *  woodpecker is put where the wood is old and rotten enough to be hollow; a squirrel where the trees bear what it caches.
 *  The two overlap over the old temperate woods, which is where a player finds hollows being made and hollows being lived
 *  in on the same walk.
 *
 *  <h2>Scale (R302)</h2>
 *  Both are drawn well over life size, as R302 asks of any small animal that earns its place: a player has to be able to
 *  see a woodpecker on a trunk from across a clearing and put a cursor on a squirrel going up one. The woodpecker is a
 *  third of a block across and half a block tall on the bark; the squirrel is about a rabbit's size before its tail. */
public final class WoodlandLife {
    private WoodlandLife() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    public static final EntityType<Woodpecker> WOODPECKER=EntityType.Builder.of(Woodpecker::new,MobCategory.CREATURE)
            .sized(.36F,.9F).eyeHeight(.75F).clientTrackingRange(10)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("woodpecker")));
    public static final EntityType<Squirrel> SQUIRREL=EntityType.Builder.of(Squirrel::new,MobCategory.CREATURE)
            .sized(.4F,.45F).eyeHeight(.34F).clientTrackingRange(10)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("squirrel")));
    public static final Item WOODPECKER_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("woodpecker_spawn_egg"))).spawns(WOODPECKER).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    public static final Item SQUIRREL_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("squirrel_spawn_egg"))).spawns(SQUIRREL).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** A woodpecker holds a territory, so it comes alone or as a pair; squirrels are commoner and come in twos and
     *  threes, because a wood with one squirrel in it has nobody to steal caches from. */
    static final int WOODPECKER_WEIGHT=6,WOODPECKER_LEAST=1,WOODPECKER_MOST=2;
    static final int SQUIRREL_WEIGHT=12,SQUIRREL_LEAST=2,SQUIRREL_MOST=4;

    /** The coarse filters. Every wood vanilla names; the fine rule refuses the young and the dry. They live in
     *  {@link org.realisticworldgen.fabric.mob.MobSpawns} beside the fine rules, so the census reads the same lists. */
    static final java.util.List<ResourceKey<Biome>> DEAD_WOODS=org.realisticworldgen.fabric.mob.MobSpawns.DEAD_WOOD_BIOMES;
    static final java.util.List<ResourceKey<Biome>> NUT_WOODS=org.realisticworldgen.fabric.mob.MobSpawns.NUT_WOOD_BIOMES;

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("woodpecker"),WOODPECKER);
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("squirrel"),SQUIRREL);
        Registry.register(BuiltInRegistries.ITEM,id("woodpecker_spawn_egg"),WOODPECKER_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("squirrel_spawn_egg"),SQUIRREL_SPAWN_EGG);
        // A woodpecker is put on the floor of its wood, like any creature; the first thing it does is fly to a trunk.
        SpawnPlacements.register(WOODPECKER,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Woodpecker::checkSpawnRules);
        SpawnPlacements.register(SQUIRREL,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Squirrel::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->{
            entries.accept(WOODPECKER_SPAWN_EGG);entries.accept(SQUIRREL_SPAWN_EGG);
        });
    }
    /** The biome lists reach vanilla's own tables at load, so they are the initializer's. */
    public static void registerSpawns() {
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(DEAD_WOODS),MobCategory.CREATURE,WOODPECKER,
                WOODPECKER_WEIGHT,WOODPECKER_LEAST,WOODPECKER_MOST);
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(NUT_WOODS),MobCategory.CREATURE,SQUIRREL,
                SQUIRREL_WEIGHT,SQUIRREL_LEAST,SQUIRREL_MOST);
    }
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(WOODPECKER,Woodpecker.createAttributes());
        FabricDefaultAttributeRegistry.register(SQUIRREL,Squirrel.createAttributes());
    }
    public static MobSpawnSettings.SpawnerData woodpeckerSpawner() {
        return new MobSpawnSettings.SpawnerData(WOODPECKER,net.minecraft.util.valueproviders.UniformInt.of(WOODPECKER_LEAST,WOODPECKER_MOST));
    }
    public static MobSpawnSettings.SpawnerData squirrelSpawner() {
        return new MobSpawnSettings.SpawnerData(SQUIRREL,net.minecraft.util.valueproviders.UniformInt.of(SQUIRREL_LEAST,SQUIRREL_MOST));
    }
}
