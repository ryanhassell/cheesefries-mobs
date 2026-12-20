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
import org.realisticworldgen.planet.Freezing;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.TermiteMounds;

import java.util.List;
import java.util.function.BiPredicate;

/** BIG FAUNA BF-B7 (1.0, 1.8, 2.5). The hippo's entity type, spawn egg, registration, biome list and column rule. Called from
 *  {@link BigFaunaContent} (one line in each of its three methods).
 *
 *  <p>SPAWNING IS IN TWO LAYERS: the biome list is the coarse filter (the warm rivers, which no vanilla animal lists), and the real rule
 *  is {@link #hippoPoolColumn}, read from the planet model at the column through {@link Hippo#checkSpawnRules}. The hippo is put down IN
 *  its pool, on the bed (the crayfish's placement), because that is where it spends the day. */
public final class HippoContent {
    private HippoContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}
    private static ResourceKey<Biome> ours(String path) {return ResourceKey.create(Registries.BIOME,id(path));}

    /** 1.7 wide, 1.6 tall: a sniffer-sized loaf (1.0). A creature, so it persists. */
    public static final EntityType<Hippo> HIPPO=EntityType.Builder.of(Hippo::new,MobCategory.CREATURE)
            .sized(Hippo.WIDE,Hippo.TALL).eyeHeight(Hippo.EYES).clientTrackingRange(10)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("hippo")));
    public static final Item HIPPO_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("hippo_spawn_egg"))).spawns(HIPPO).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** The biome spawn: a pod of 2 to 4, fairly common in the river lists; the land stock tops it up (1.0: 6 / 6 / 3-6). */
    static final int WEIGHT=6,LEAST=2,MOST=4;
    /** The coarse filter: the river biomes. The mod's warm water-colour rivers are added by key. No vanilla animal lists a river, so
     *  no vanilla share is touched. */
    static final List<ResourceKey<Biome>> BIOMES=List.of(Biomes.RIVER);

    /** The land stock's row (1.0): most, at once, group, spread, ring. */
    public static final int STOCK_MOST=6,STOCK_AT_ONCE=6,STOCK_GROUP_MIN=3,STOCK_GROUP_MAX=6;

    // ---------------------------------------------------------------- the column rule

    /** The water over the bed a hippo's pool has, blocks (1.0: "river or lake water 1.5 to 3 deep"). */
    public static final double DEPTH_MIN=1.5,DEPTH_MAX=3.0;
    /** How far from a river's centre line its channel counts (the crayfish's), in channel widths. */
    public static final double CHANNEL=MobSpawns.CRAYFISH_CHANNEL;
    /** Grassland must lie within this far of the pool, found on two rings of eight points. */
    public static final int GRASS_RING=32,GRASS_NEAR=16;
    /** The ring offsets: compass points and diagonals at {@link #GRASS_NEAR} then at {@link #GRASS_RING}. */
    public static final int[][] RING={{16,0},{-16,0},{0,16},{0,-16},{11,11},{11,-11},{-11,11},{-11,-11},
            {32,0},{-32,0},{0,32},{0,-32},{23,23},{23,-23},{-23,23},{-23,-23}};

    /** The depth of the water over the bed at a column, or NaN for none: a river channel (water above the sea) or a lake. */
    public static double waterDepth(double height,double riverWater,double channelDistance,double lakeWater,int sea) {
        if(channelDistance<CHANNEL&&Double.isFinite(riverWater)&&riverWater>sea+1) return riverWater-height;
        if(Double.isFinite(lakeWater)&&lakeWater>sea+.01) return lakeWater-height;
        return Double.NaN;
    }
    /** The pool itself, pure: a depth of 1.5 to 3 under unfrozen water in the warm band. */
    public static boolean pool(double depth,double thermal,double temperature) {
        return !Double.isNaN(depth)&&depthInRange(depth)&&warm(thermal)
                &&unfrozen(temperature);
    }
    static boolean depthInRange(double depth) {return depth>=DEPTH_MIN&&depth<=DEPTH_MAX;}
    static boolean warm(double thermal) {return thermal>MobSpawns.WARM_BAND;}
    static boolean unfrozen(double temperature) {return temperature>Freezing.MOVING_WATER;}
    /** Census (BF-CENSUS-2): the pool's atoms on their own, in the order water, depth in range, thermal, unfrozen; and then the grass
     *  ring. The rule is all five. Each is the very expression {@link #pool} and {@link #country} use. */
    static final String[] CLAUSES={"water","depth1.5-3","thermal>.13","unfrozen","grass32"};
    static boolean[] clauses(PlanetModel planet,int blockX,int blockZ) {
        var column=planet.column(blockX,blockZ);
        double depth=waterDepth(column.height(),column.riverWater(),column.channelDistance(),column.water(),planet.config.seaLevel());
        return new boolean[] {!Double.isNaN(depth),depthInRange(depth),
                warm(MobSpawns.thermal(planet,blockX,blockZ)),unfrozen(column.temperature()),
                country(true,(x,z)->MobSpawns.grazedGrasslandColumn(planet,x,z),blockX,blockZ)};
    }
    /** The hippo's country, pure: a pool at the column and grassland at the column or on any of the sixteen ring points. {@code grass}
     *  answers for one column. */
    public static boolean country(boolean pool,BiPredicate<Integer,Integer> grass,int x,int z) {
        if(!pool) return false;
        for(int[] o:RING) if(grass.test(x+o[0],z+o[1])) return true;
        return false;
    }
    /** The rule on the planet model: a warm river or lake pool, grassland within 32. */
    public static boolean hippoPoolColumn(PlanetModel planet,int blockX,int blockZ) {
        var column=planet.column(blockX,blockZ);
        double depth=waterDepth(column.height(),column.riverWater(),column.channelDistance(),column.water(),planet.config.seaLevel());
        if(!pool(depth,MobSpawns.thermal(planet,blockX,blockZ),column.temperature())) return false;
        return country(true,(x,z)->MobSpawns.grazedGrasslandColumn(planet,x,z),blockX,blockZ);
    }
    /** The level-side form: water at the cell and over it (room for the body) and the column rule. */
    public static boolean inHippoPool(LevelAccessor level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        if(planet==null) return false;
        if(!level.getFluidState(pos).is(FluidTags.WATER)||!level.getBlockState(pos.above()).getCollisionShape(level,pos.above()).isEmpty()) return false;
        return hippoPoolColumn(planet,pos.getX(),pos.getZ());
    }

    // ---------------------------------------------------------------- registration

    /** Called from {@link BigFaunaContent#register()}. */
    static void register() {
        // Idempotent: a test that boots the registries and then calls BigFaunaContent.register() again must not hit the frozen registry.
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id("hippo"))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("hippo"),HIPPO);
        Registry.register(BuiltInRegistries.ITEM,id("hippo_spawn_egg"),HIPPO_SPAWN_EGG);
        SpawnPlacements.register(HIPPO,SpawnPlacementTypes.IN_WATER,Heightmap.Types.OCEAN_FLOOR,Hippo::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(HIPPO_SPAWN_EGG));
        // One BIG pool: the land stock's hippos, at most STOCK_MOST of them near one player, each a wide body.
    }
    /** Called from {@link BigFaunaContent#registerAttributes()}: the attributes. */
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(HIPPO,Hippo.createAttributes());
    }
    /** Called from {@link BigFaunaContent#registerSpawns()} (the initializer only: Fabric's biome modification has no in-memory form). */
    static void registerSpawns() {
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(BIOMES).or(BiomeSelectors.includeByKey(ours("muddy_river"),ours("clear_river"),
                ours("blackwater_river"))),MobCategory.CREATURE,HIPPO,WEIGHT,LEAST,MOST);
    }
    /** Named so a test can hold the spawner entry the biome list gives without loading the biome registry. */
    public static MobSpawnSettings.SpawnerData hippoSpawnerData() {
        return new MobSpawnSettings.SpawnerData(HIPPO,net.minecraft.util.valueproviders.UniformInt.of(LEAST,MOST));
    }
}
