package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.StockBudget;
import org.realisticworldgen.planet.PlanetModel;

import java.util.List;
import java.util.function.BiPredicate;

/** BIG FAUNA BF-B2 (1.0, 1.3, 2.5). The moose's entity type, spawn egg, registration, biome lists and column rule. Called from
 *  {@link BigFaunaContent} (one line in {@code register()}, one in {@code registerAttributes()}).
 *
 *  <p>SPAWNING IS IN TWO LAYERS, as every animal here does it: the biome list below is the coarse filter, and the real rule is
 *  {@link #mooseColumn}, read from the planet model's own fields at the column through {@link Moose#checkSpawnRules}. */
public final class MooseContent {
    private MooseContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}
    private static ResourceKey<Biome> ours(String path) {return ResourceKey.create(Registries.BIOME,id(path));}

    /** 1.4 wide, 2.2 tall: a horse's width, a camel's height (1.0). A creature, so it persists. */
    public static final EntityType<Moose> MOOSE=EntityType.Builder.of(Moose::new,MobCategory.CREATURE)
            .sized(Moose.WIDE,Moose.TALL).eyeHeight(Moose.EYES).clientTrackingRange(10)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("moose")));
    public static final Item MOOSE_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("moose_spawn_egg"))).spawns(MOOSE).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** The biome spawn: a solitary or paired animal (1 to 2), uncommon in the list; the land stock tops it up. */
    static final int WEIGHT=3,LEAST=1,MOST=2;
    /** The coarse filter: the taiga biomes and the swamp (cold columns only, by the fine rule). This mod's peat bog is added by key. */
    static final List<ResourceKey<Biome>> BIOMES=List.of(Biomes.TAIGA,Biomes.OLD_GROWTH_SPRUCE_TAIGA,Biomes.OLD_GROWTH_PINE_TAIGA,
            Biomes.SNOWY_TAIGA,Biomes.SWAMP);

    /** The land stock's row (BIG FAUNA 1.0): most, at once, group, spread, ring. */
    public static final int STOCK_MOST=3,STOCK_AT_ONCE=2,STOCK_GROUP_MIN=1,STOCK_GROUP_MAX=2;

    // ---------------------------------------------------------------- the column rule

    /** The boreal band: cool enough for the taiga, warm enough that fresh water runs (the beaver valley's cold-stream band). */
    public static final double COLDEST=MobSpawns.FRESH_COLDEST,WARMEST=MobSpawns.STREAM_WARMEST;
    /** How far a lake, a river margin or a wetland may lie from the column (blocks), on an 8-point ring. */
    public static final int WATER_RING=24;
    /** The eight ring offsets at {@link #WATER_RING}: the compass points and the diagonals. */
    public static final int[][] RING={{24,0},{-24,0},{0,24},{0,-24},{17,17},{17,-17},{-17,17},{-17,-17}};

    /** Whether a thermal value is in the boreal band. */
    public static boolean boreal(double thermal) {return thermal>=COLDEST&&thermal<=WARMEST;}

    /** The moose's country, pure: a dry land column in the boreal band with water (or wetland) at the column or at any of the eight
     *  points {@link #WATER_RING} blocks round it. {@code wet} answers for one column. */
    public static boolean country(boolean land,double thermal,BiPredicate<Integer,Integer> wet,int x,int z) {
        if(!land||!boreal(thermal)) return false;
        if(wet.test(x,z)) return true;
        for(int[] o:RING) if(wet.test(x+o[0],z+o[1])) return true;
        return false;
    }
    /** The rule on the planet model: boreal, dry ground, and fresh margin, pond or wetland within 24. */
    public static boolean mooseColumn(PlanetModel planet,int blockX,int blockZ) {
        var column=planet.column(blockX,blockZ);
        double ground=column.height();
        boolean land=ground>planet.config.seaLevel()&&!(Double.isFinite(column.water())&&column.water()>ground-.5);
        if(!land) return false;
        double thermal=MobSpawns.thermal(planet,blockX,blockZ);
        return country(true,thermal,(x,z)->MobSpawns.freshMarginColumn(planet,x,z)||MobSpawns.pondColumn(planet,x,z),blockX,blockZ);
    }
    /** The level-side form: the column rule plus room to stand and dry solid ground under it. */
    public static boolean onMooseGround(LevelAccessor level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        if(planet==null) return false;
        if(!level.getBlockState(pos).isAir()||!level.getBlockState(pos.above()).isAir()||!level.getBlockState(pos.above(2)).isAir()) return false;
        var under=level.getBlockState(pos.below());
        if(!under.isSolid()||under.getFluidState().is(FluidTags.WATER)) return false;
        return mooseColumn(planet,pos.getX(),pos.getZ());
    }

    // ---------------------------------------------------------------- registration

    /** Called from {@link BigFaunaContent#register()}. */
    static void register() {
        // Idempotent: a test that boots the registries and then calls BigFaunaContent.register() again must not hit the frozen registry.
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id("moose"))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("moose"),MOOSE);
        Registry.register(BuiltInRegistries.ITEM,id("moose_spawn_egg"),MOOSE_SPAWN_EGG);
        SpawnPlacements.register(MOOSE,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,Moose::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(MOOSE_SPAWN_EGG));
        // One BIG pool: the land stock's moose, at most STOCK_MOST of them near one player, each a wide body.
    }
    /** Called from {@link BigFaunaContent#registerAttributes()}: the attributes. */
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(MOOSE,Moose.createAttributes());
    }
    /** Called from {@link BigFaunaContent#registerSpawns()} (the initializer only: Fabric's biome modification has no in-memory form). */
    static void registerSpawns() {
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(BIOMES).or(BiomeSelectors.includeByKey(ours("peat_bog"))),
                MobCategory.CREATURE,MOOSE,WEIGHT,LEAST,MOST);
    }
    /** Named so a test can hold the spawner entry the biome list gives without loading the biome registry. */
    public static MobSpawnSettings.SpawnerData mooseSpawnerData() {
        return new MobSpawnSettings.SpawnerData(MOOSE,net.minecraft.util.valueproviders.UniformInt.of(LEAST,MOST));
    }
}
