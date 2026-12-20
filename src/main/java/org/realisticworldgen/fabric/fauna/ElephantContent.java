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

/** BIG FAUNA BF-B6 (1.0, 1.7, 2.5). The elephant's entity type, spawn egg, registration, biome list and range column. Called from
 *  {@link BigFaunaContent} (one line in each of its three methods; the {@link MooseContent} pattern).
 *
 *  <p>SPAWNING IS IN TWO LAYERS: the biome list below is the coarse filter, {@link #elephantRangeColumn} (read through
 *  {@link Elephant#checkSpawnRules}) is the real rule, asked of the planet model: grazed grassland or the mound savanna, with a river
 *  channel within {@link #RIVER_RANGE} blocks (the herd's water). */
public final class ElephantContent {
    private ElephantContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** 1.9 wide, 2.7 tall: as wide as a sniffer, as tall as an iron golem (1.0). A creature, so it persists. */
    public static final EntityType<Elephant> ELEPHANT=EntityType.Builder.of(Elephant::new,MobCategory.CREATURE)
            .sized(Elephant.WIDE,Elephant.TALL).eyeHeight(Elephant.EYES).clientTrackingRange(12)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("elephant")));
    public static final Item ELEPHANT_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("elephant_spawn_egg"))).spawns(ELEPHANT).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** The coarse biome list (BIG-FAUNA 1.0): the savannas. */
    static final List<ResourceKey<Biome>> BIOMES=List.of(Biomes.SAVANNA,Biomes.SAVANNA_PLATEAU,Biomes.WINDSWEPT_SAVANNA);
    /** The spawn weight and the group (a herd of 3 to 6); the land stock tops the herds up to six. */
    static final int WEIGHT=5,LEAST=3,MOST=6;
    /** The lone bull entry (BIG-FAUNA 1.0, 1 group in 4): a second spawner of exactly one, forced male by {@link Elephant#loneBull}.
     *  Weight 2 against the herd's 5 gives 2 groups in 7 (29 percent), the nearest whole weights to one in four. */
    static final int LONE_WEIGHT=2,LONE_SIZE=1;
    /** The most live elephants one player holds, for the {@link StockBudget} ledger (a wide body: BIG). */
    public static final int STOCK_MOST=6;

    // ---------------------------------------------------------------- the range column

    /** How far a herd's river may lie from the column (blocks), on the two rings of eight points. */
    public static final int RIVER_RANGE=48,RIVER_NEAR=24;

    /** The pure rule: grassland (grazed, or the mound savanna) with a river channel at the column or on a ring round it. {@code river} answers
     *  for one column. */
    public static boolean range(boolean grassland,BiPredicate<Integer,Integer> river,int x,int z) {
        if(!grassland) return false;
        if(river.test(x,z)) return true;
        for(int ring:new int[] {RIVER_NEAR,RIVER_RANGE}) {
            for(int a=0;a<8;a++) {
                double angle=a*Math.PI/4;
                if(river.test(x+(int)Math.round(ring*Math.cos(angle)),z+(int)Math.round(ring*Math.sin(angle)))) return true;
            }
        }
        return false;
    }
    /** The rule on the planet model. */
    public static boolean elephantRangeColumn(PlanetModel planet,int blockX,int blockZ) {
        if(!warmBand(MobSpawns.thermal(planet,blockX,blockZ))) return false;
        boolean grass=MobSpawns.grazedGrasslandColumn(planet,blockX,blockZ)||MobSpawns.moundSavannaColumn(planet,blockX,blockZ);
        return range(grass,riverTest(planet),blockX,blockZ);
    }
    /** BF-CENSUS-3. The warm or hot thermal band only (over {@link MobSpawns#WARM_BAND}): the grazed rule's own bar opens the cool band. */
    static boolean warmBand(double thermal) {return thermal>MobSpawns.WARM_BAND;}
    private static BiPredicate<Integer,Integer> riverTest(PlanetModel planet) {
        return (x,z)->planet.column(x,z).channelDistance()<MobSpawns.CHANNEL_MARGIN;
    }
    /** Census (BF-CENSUS-2): the rule is (grazed || moundSavanna) && river48. */
    static final String[] CLAUSES={"thermal>.13","grazed","moundSavanna","river48"};
    static boolean[] clauses(PlanetModel planet,int blockX,int blockZ) {
        return new boolean[] {warmBand(MobSpawns.thermal(planet,blockX,blockZ)),MobSpawns.grazedGrasslandColumn(planet,blockX,blockZ),MobSpawns.moundSavannaColumn(planet,blockX,blockZ),
                range(true,riverTest(planet),blockX,blockZ)};
    }
    /** The level-side form: room to stand (2.7 tall) and dry solid ground under it, then the column rule. */
    public static boolean onElephantGround(LevelAccessor level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        if(planet==null) return false;
        if(!level.getBlockState(pos).isAir()||!level.getBlockState(pos.above()).isAir()||!level.getBlockState(pos.above(2)).isAir()) return false;
        var under=level.getBlockState(pos.below());
        if(!under.isSolid()||under.getFluidState().is(FluidTags.WATER)) return false;
        return elephantRangeColumn(planet,pos.getX(),pos.getZ());
    }


    // ---------------------------------------------------------------- registration

    /** Called from {@link BigFaunaContent#register()}. */
    static void register() {
        // Idempotent (as the moose is): a test that boots the registries and then calls BigFaunaContent.register() must not hit the frozen registry.
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id("elephant"))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("elephant"),ELEPHANT);
        Registry.register(BuiltInRegistries.ITEM,id("elephant_spawn_egg"),ELEPHANT_SPAWN_EGG);
        SpawnPlacements.register(ELEPHANT,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,Elephant::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(ELEPHANT_SPAWN_EGG));
    }
    /** Called from {@link BigFaunaContent#registerAttributes()}. */
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(ELEPHANT,Elephant.createAttributes());
    }
    /** Called from {@link BigFaunaContent#registerSpawns()} (the initializer only: Fabric's biome modification has no in-memory form). */
    static void registerSpawns() {
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(BIOMES),MobCategory.CREATURE,ELEPHANT,WEIGHT,LEAST,MOST);
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(BIOMES),MobCategory.CREATURE,ELEPHANT,LONE_WEIGHT,LONE_SIZE,LONE_SIZE);
    }
    /** Named so a test can hold the spawner entry the biome list gives without loading the biome registry. */
    public static MobSpawnSettings.SpawnerData elephantSpawnerData() {
        return new MobSpawnSettings.SpawnerData(ELEPHANT,net.minecraft.util.valueproviders.UniformInt.of(LEAST,MOST));
    }
}
