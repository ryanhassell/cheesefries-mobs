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
import net.minecraft.tags.TagKey;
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
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetModel;

import java.util.List;

/** MORE FAUNA MF-B4. The raccoon's entity type, spawn egg, registration, biome list and column rule. Called from
 *  {@link MoreFaunaContent} (one line under the raccoon's SLOT in each of {@code register()}, {@code registerAttributes()} and
 *  {@code registerSpawns()}).
 *
 *  <p>SPAWNING IS IN TWO LAYERS, as every animal here does it: the biome list below is the coarse filter, and the real rule is
 *  {@link #raccoonBankColumn}, the otter's fresh bank in the temperate band, read at the column through
 *  {@link Raccoon#checkSpawnRules}. The animal is DARK until its install card lists it live: {@link #registerSpawns()} adds nothing
 *  before that, and the stock row (in {@code LandStock.moreFauna()}) is gated on {@link MoreFaunaContent#live(String)} by LandStock.
 *
 *  <p>RUN1 rule S: the grandfathered lists (forest, flower forest, the birches, dark forest, swamp) take no new weight, so the biome
 *  list is the open ones only; the stock row carries the raccoon into every wooded bank near a player. */
public final class RaccoonContent {
    private RaccoonContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** .3 x .4 (rule Z: a low body, rump .375 + .025), eye height .3. A creature, so it persists. */
    public static final EntityType<Raccoon> RACCOON=EntityType.Builder.of(Raccoon::new,MobCategory.CREATURE)
            .sized(Raccoon.WIDTH,Raccoon.HEIGHT).eyeHeight(.3F).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("raccoon")));
    public static final Item RACCOON_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("raccoon_spawn_egg"))).spawns(RACCOON).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    /** What it takes off the ground (data: {@code data/realistic_worldgen/tags/item/raccoon_food.json}). */
    public static final TagKey<Item> RACCOON_FOOD=TagKey.create(Registries.ITEM,id("raccoon_food"));

    /** The biome spawn: the otter's weight is 12; the raccoon is a pair or a mother with kits (1 to 2), weight 6 in the open lists. */
    public static final int WEIGHT=6,LEAST=1,MOST=2;
    /** The coarse filter: only the lists RUN1 rule S leaves open. The mangrove swamp and the meadow were on the page, and are DROPPED:
     *  both are grandfathered at a cap equal to today's mod weight ({@code SpawnTableTests}: mangrove 47, meadow 22), so any weight over
     *  it breaks the half bound (rule S says the card drops the list and never raises a cap). The stock row still reaches their banks. */
    public static final List<ResourceKey<Biome>> BIOMES=List.of(Biomes.RIVER,Biomes.PLAINS,Biomes.SPARSE_JUNGLE,FaunaBiomes.PRAIRIE_POTHOLES);

    /** The land stock's row (raccoon.md 4): most, at once, group, spread, ring (the near ring). */
    public static final int STOCK_MOST=4,STOCK_AT_ONCE=3,STOCK_GROUP_MIN=1,STOCK_GROUP_MAX=3,STOCK_SPREAD=1;

    // ---------------------------------------------------------------- the column rule

    /** The raccoon's bank, pure: the otter's fresh margin, and warmer than the boreal line. */
    public static boolean raccoonBank(boolean otterBank,double thermal) {return Raccoon.raccoonBank(otterBank,thermal);}
    /** The rule on the planet model: {@link MobSpawns#otterBankColumn} AND a thermal above {@link MobSpawns#BOREAL_GONE}. */
    public static boolean raccoonBankColumn(PlanetModel planet,int blockX,int blockZ) {
        return MobSpawns.otterBankColumn(planet,blockX,blockZ)&&MobSpawns.thermal(planet,blockX,blockZ)>MobSpawns.BOREAL_GONE;
    }

    // ---------------------------------------------------------------- registration

    /** Called from {@link MoreFaunaContent#register()}. */
    static void register() {
        // Idempotent: a test that boots the registries and then calls MoreFaunaContent.register() again must not hit the frozen registry.
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id("raccoon"))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("raccoon"),RACCOON);
        Registry.register(BuiltInRegistries.ITEM,id("raccoon_spawn_egg"),RACCOON_SPAWN_EGG);
        SpawnPlacements.register(RACCOON,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,Raccoon::checkSpawnRules);
        // The egg is dark with the animal: it is in the creative tab only once the animal is live.
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->{
            if(MoreFaunaContent.live("raccoon")) entries.accept(RACCOON_SPAWN_EGG);
        });
    }
    /** Called from {@link MoreFaunaContent#registerAttributes()}: the attributes. */
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(RACCOON,Raccoon.createAttributes());
    }
    /** Called from {@link MoreFaunaContent#registerSpawns()} (the initializer only: Fabric's biome modification has no in-memory form).
     *  The ONLY place its {@code addSpawn} lives, and nothing is added while the animal is dark. */
    static void registerSpawns() {
        if(!MoreFaunaContent.live("raccoon")) return;
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(BIOMES),MobCategory.CREATURE,RACCOON,WEIGHT,LEAST,MOST);
    }
    /** Named so a test can hold the spawner entry the biome list gives without loading the biome registry. */
    public static MobSpawnSettings.SpawnerData raccoonSpawnerData() {
        return new MobSpawnSettings.SpawnerData(RACCOON,net.minecraft.util.valueproviders.UniformInt.of(LEAST,MOST));
    }
}
