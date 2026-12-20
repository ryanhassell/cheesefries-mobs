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

import java.util.List;

/** R298, R300, R302. The herds of the cold north, and the one thing they leave behind.
 *
 *  SPAWNING IS IN TWO LAYERS, as every animal here does it and as R202 asks. The biome lists below are the coarse
 *  filter -- all vanilla's spawner machinery can be told -- and the REAL rules are
 *  {@link org.realisticworldgen.fabric.mob.MobSpawns#tundraColumn} and
 *  {@link org.realisticworldgen.fabric.mob.MobSpawns#coldRangeColumn}, which read R223's own frozen-ground and
 *  aridity fields at the column through {@link MuskOx#checkSpawnRules} and {@link Reindeer#checkSpawnRules}. The
 *  census measures the second layer, because the second layer is what the game actually does.
 *
 *  THE TWO LISTS ARE NOT THE SAME LIST and that is the point of having two animals. R298 puts the musk ox on "the
 *  patterned ground and tundra of R223" -- the frozen, open, low country and nothing else. R300 puts the reindeer on
 *  "the tundra, bog and boreal country of the cold north", which is that plus a whole thermal band warmer and the
 *  peat bogs besides. They overlap on the tundra, which is where a wolf pack gets to choose which herd to test, and
 *  they part on either side of it, which is what stops the two animals reading as one animal in two skins.
 *
 *  COARSE WOOL (R302's "use"). A musk ox drops it, four of it makes one white wool, and that is the whole of its place
 *  in the game -- deliberately. There are no sheep on the tundra and the country has no other wool in it, so a player
 *  who wants a bed above the treeline has to deal with a herd that forms a ring when he comes near. That is a use worth
 *  the trouble and it upends nothing: it is the wool recipe that already exists, reached by a harder road. */
public final class HerdContent {
    private HerdContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}
    private static ResourceKey<Biome> ours(String path) {return ResourceKey.create(Registries.BIOME,id(path));}

    /** R298. A metre and a half to the shoulder hump and one and a third across: heavier and lower than a cow, which is
     *  what a musk ox is. Calibrated against `gradlew vanillaProportions` -- a polar bear is 1.4 by 1.4 and a cow .9 by
     *  1.4, and this animal is a polar bear's width on a cow's height with a great deal more in front of it.
     *
     *  A creature, so it persists: a herd a player walked away from must be the same herd when he comes back, or the
     *  ring he watched form means nothing. Tracked far, because the ring is a thing you watch from a distance. */
    public static final EntityType<MuskOx> MUSK_OX=EntityType.Builder.of(MuskOx::new,MobCategory.CREATURE)
            .sized(1.35F,1.45F).eyeHeight(1.28F).clientTrackingRange(12)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("musk_ox")));
    public static final Item MUSK_OX_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("musk_ox_spawn_egg"))).spawns(MUSK_OX).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** R300. Taller than the musk ox and much narrower, and the extra height is antler: a reindeer's silhouette is a
     *  deer with a tree on its head, and the hitbox has to hold the tree or a player's arrow goes through it. */
    public static final EntityType<Reindeer> REINDEER=EntityType.Builder.of(Reindeer::new,MobCategory.CREATURE)
            .sized(.95F,1.85F).eyeHeight(1.52F).clientTrackingRange(12)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("reindeer")));
    public static final Item REINDEER_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("reindeer_spawn_egg"))).spawns(REINDEER).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** R298, R302. Coarse wool: the qiviut and guard hair a musk ox sheds, and the only wool above the treeline. */
    public static final Item COARSE_WOOL=new Item(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("coarse_wool"))));

    /** SMALL HERDS, which R298 says by name. Three to six is a musk ox herd, and it is small enough that a pack of
     *  wolves can plausibly outnumber a thin one -- which is the only way a ring is ever broken. */
    static final int OX_WEIGHT=8,OX_LEAST=3,OX_MOST=6;
    /** LOOSE HERDS, which is R300's word, and larger: reindeer come in numbers and string out along a route. */
    static final int DEER_WEIGHT=10,DEER_LEAST=4,DEER_MOST=8;

    /** The coarse filter for R298: the frozen open country, and this mod's own patterned ground, which is the biome
     *  R223 lays over exactly the ground the fine rule wants. */
    static final List<ResourceKey<Biome>> TUNDRA=List.of(
            Biomes.SNOWY_PLAINS,Biomes.ICE_SPIKES,Biomes.SNOWY_SLOPES);
    /** The coarse filter for R300: the same, plus the taiga and this mod's peat bog, because R300 names the bog and the
     *  boreal country and the musk ox's requirement does not. */
    static final List<ResourceKey<Biome>> COLD_RANGE=List.of(
            Biomes.SNOWY_PLAINS,Biomes.ICE_SPIKES,Biomes.SNOWY_SLOPES,Biomes.GROVE,
            Biomes.SNOWY_TAIGA,Biomes.TAIGA,Biomes.OLD_GROWTH_SPRUCE_TAIGA,Biomes.OLD_GROWTH_PINE_TAIGA);

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("musk_ox"),MUSK_OX);
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("reindeer"),REINDEER);
        Registry.register(BuiltInRegistries.ITEM,id("musk_ox_spawn_egg"),MUSK_OX_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("reindeer_spawn_egg"),REINDEER_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("coarse_wool"),COARSE_WOOL);
        // Written here rather than left to Fabric's mob builder so the in-memory tests, which have no mixins, register
        // the same way the game does.
        SpawnPlacements.register(MUSK_OX,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                MuskOx::checkSpawnRules);
        SpawnPlacements.register(REINDEER,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Reindeer::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->{
            entries.accept(MUSK_OX_SPAWN_EGG);entries.accept(REINDEER_SPAWN_EGG);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS).register(entries->entries.accept(COARSE_WOOL));
    }
    /** The biome half, through Fabric's biome modification, which reaches vanilla's biomes at data load and so belongs
     *  to the initializer rather than to WorldgenContent.register. This mod's own two cold biomes are added by key in
     *  the same call, because a biome this mod owns is still only the coarse layer. */
    public static void registerSpawns() {
        BiomeModifications.addSpawn(
                BiomeSelectors.includeByKey(TUNDRA).or(BiomeSelectors.includeByKey(ours("patterned_ground"))),
                MobCategory.CREATURE,MUSK_OX,OX_WEIGHT,OX_LEAST,OX_MOST);
        BiomeModifications.addSpawn(
                BiomeSelectors.includeByKey(COLD_RANGE)
                        .or(BiomeSelectors.includeByKey(ours("patterned_ground")))
                        .or(BiomeSelectors.includeByKey(ours("peat_bog"))),
                MobCategory.CREATURE,REINDEER,DEER_WEIGHT,DEER_LEAST,DEER_MOST);
    }
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(MUSK_OX,MuskOx.createAttributes());
        FabricDefaultAttributeRegistry.register(REINDEER,Reindeer.createAttributes());
    }
    /** Named so a test can hold the spawner entries the biome lists give without loading the biome registry. */
    public static MobSpawnSettings.SpawnerData muskOxSpawnerData() {
        return new MobSpawnSettings.SpawnerData(MUSK_OX,net.minecraft.util.valueproviders.UniformInt.of(OX_LEAST,OX_MOST));
    }
    public static MobSpawnSettings.SpawnerData reindeerSpawnerData() {
        return new MobSpawnSettings.SpawnerData(REINDEER,net.minecraft.util.valueproviders.UniformInt.of(DEER_LEAST,DEER_MOST));
    }
}
