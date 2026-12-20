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
import org.realisticworldgen.fabric.AtacamaContent;
import org.realisticworldgen.fabric.ParamoContent;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.StockBudget;
import org.realisticworldgen.planet.Paramos;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.TermiteMounds;
import org.realisticworldgen.planet.Wetlands;

import java.util.List;
import java.util.function.BiPredicate;

/** BIG FAUNA BF-B9 (1.0, 1.10, 2.5). The Andean condor's entity type, spawn egg, registration, biome list and column rule. Called from
 *  {@link BigFaunaContent} (one line in each of its three methods).
 *
 *  <p>SPAWNING IS IN TWO LAYERS: the biome list is the coarse filter (the paramo, the lomas, the meadows and the snowy slopes) and the real rule
 *  is {@link #condorColumn}, read from the planet model at the column through {@link Condor#checkSpawnRules}: paramo or montane grassland with
 *  a crag within 48 for the roost. At any hour (the land stock's row is {@code When.ANY}). */
public final class CondorContent {
    private CondorContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** .8 wide, 1.0 tall (1.0): the wings reach out past the box. A creature, so it persists; tracked far (it is watched from below). */
    public static final EntityType<Condor> CONDOR=EntityType.Builder.of(Condor::new,MobCategory.CREATURE)
            .sized(Condor.WIDE,Condor.TALL).eyeHeight(Condor.EYES).clientTrackingRange(16)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("andean_condor")));
    public static final Item CONDOR_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("andean_condor_spawn_egg"))).spawns(CONDOR).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** The biome spawn: a scarce pair or single; the land stock tops it up (1.0: 3 / 2 / 1-2). */
    static final int WEIGHT=2,LEAST=1,MOST=2;
    /** The coarse filter: the snowy slopes (vanilla's meadow is already at its grandfathered cap in SpawnTableTests, so a weight there would break it;
     *  the land stock's column rule covers the meadows anyway). The mod's own paramo and lomas are added by key. */
    static final List<ResourceKey<Biome>> BIOMES=List.of(Biomes.SNOWY_SLOPES);

    /** The land stock's row (1.0): most, at once, group. */
    public static final int STOCK_MOST=3,STOCK_AT_ONCE=2,STOCK_GROUP_MIN=1,STOCK_GROUP_MAX=2;

    // ---------------------------------------------------------------- the column rule

    /** A crag must lie within this far, found at the column, on the ring of eight points at half of it or on the ring at all of it. */
    public static final int CRAG_RING=48,CRAG_NEAR=24;
    public static final int[][] RING={{24,0},{-24,0},{0,24},{0,-24},{17,17},{17,-17},{-17,17},{-17,-17},
            {48,0},{-48,0},{0,48},{0,-48},{34,34},{34,-34},{-34,34},{-34,-34}};
    /** Montane grassland: open ground no further under the local treeline than this (metres), and higher above the sea than the second. */
    public static final double TREELINE_BELOW=60,MONTANE_LOW=150;

    /** The condor's country, pure: the habitat at the column and a crag at the column or on any of the sixteen ring points. */
    public static boolean country(boolean habitat,BiPredicate<Integer,Integer> crag,int x,int z) {
        if(!habitat) return false;
        if(crag.test(x,z)) return true;
        for(int[] o:RING) if(crag.test(x+o[0],z+o[1])) return true;
        return false;
    }
    /** Montane grassland (the lomas' and the meadows' stand-in): dry land well above the sea, open of canopy, no wetland, and not far under
     *  the treeline. */
    public static boolean montaneGrass(PlanetModel planet,int blockX,int blockZ) {
        var column=planet.column(blockX,blockZ);
        int sea=planet.config.seaLevel();
        if(!high(column,sea)) return false;
        if(!dry(column)) return false;
        if(!notWetland(column)) return false;
        var at=planet.grid.facePoint(blockX,blockZ);
        double hab=planet.ecoregions().habitability(at.face(),at.u(),at.v(),column,0);
        if(!open(hab)) return false;
        return nearTreeline(planet,blockX,blockZ);
    }
    // The montane grass clauses, one each, shared by the rule above and by the census (BF-CENSUS-2).
    static boolean high(PlanetModel.Sample column,int sea) {return column.height()>sea+MONTANE_LOW;}
    static boolean dry(PlanetModel.Sample column) {return !(Double.isFinite(column.water())&&column.water()>column.height()-.5);}
    static boolean notWetland(PlanetModel.Sample column) {return column.wetland()<Wetlands.BIOME_BAR;}
    static boolean open(double hab) {return hab<TermiteMounds.CANOPY_GONE;}
    static boolean nearTreeline(PlanetModel planet,int blockX,int blockZ) {
        return MobSpawns.aboveTreeline(planet,blockX,blockZ)>=-TREELINE_BELOW;
    }
    /** Census: the rule is (paramo || (high && dry && notWetland && open && nearTreeline)) && crag within 48. */
    static final String[] CLAUSES={"paramo","high>150","dry","notWetland","open","treeline-60","crag48"};
    static boolean[] clauses(PlanetModel planet,int blockX,int blockZ) {
        var column=planet.column(blockX,blockZ);
        var at=planet.grid.facePoint(blockX,blockZ);
        return new boolean[] {Paramos.of(planet).paramo(blockX,blockZ),high(column,planet.config.seaLevel()),dry(column),notWetland(column),
                open(planet.ecoregions().habitability(at.face(),at.u(),at.v(),column,0)),nearTreeline(planet,blockX,blockZ),
                country(true,(x,z)->MobSpawns.cragColumn(planet,x,z),blockX,blockZ)};
    }
    /** The rule on the planet model: paramo or montane grassland, with a crag within 48. */
    public static boolean condorColumn(PlanetModel planet,int blockX,int blockZ) {
        return condorColumn(planet,blockX,blockZ,MobSpawns.ABOVE_TREELINE);
    }
    /** The same rule with the crag's treeline bar passed in (BF-CENSUS-3: the rule above calls this with {@link MobSpawns#ABOVE_TREELINE}, -60 since BF-CENSUS-4: user yes, 2026-11-10, from the census sweeps). */
    static boolean condorColumn(PlanetModel planet,int blockX,int blockZ,double cragBar) {
        boolean habitat=Paramos.of(planet).paramo(blockX,blockZ)||montaneGrass(planet,blockX,blockZ);
        return country(habitat,(x,z)->MobSpawns.cragColumn(planet,x,z,cragBar),blockX,blockZ);
    }
    /** The level-side form: the column rule at the cell. */
    public static boolean onCondorGround(LevelAccessor level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        return planet!=null&&condorColumn(planet,pos.getX(),pos.getZ());
    }

    // ---------------------------------------------------------------- registration

    /** Called from {@link BigFaunaContent#register()}. */
    static void register() {
        // Idempotent: a test that boots the registries and then calls BigFaunaContent.register() again must not hit the frozen registry.
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id("andean_condor"))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("andean_condor"),CONDOR);
        Registry.register(BuiltInRegistries.ITEM,id("andean_condor_spawn_egg"),CONDOR_SPAWN_EGG);
        SpawnPlacements.register(CONDOR,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,Condor::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(CONDOR_SPAWN_EGG));
    }
    /** Called from {@link BigFaunaContent#registerAttributes()}: the attributes. */
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(CONDOR,Condor.createAttributes());
    }
    /** Called from {@link BigFaunaContent#registerSpawns()} (the initializer only: Fabric's biome modification has no in-memory form). */
    static void registerSpawns() {
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(BIOMES).or(BiomeSelectors.includeByKey(ParamoContent.PARAMO_BIOME,AtacamaContent.LOMAS_BIOME)),
                MobCategory.CREATURE,CONDOR,WEIGHT,LEAST,MOST);
    }
    /** Named so a test can hold the spawner entry the biome list gives without loading the biome registry. */
    public static MobSpawnSettings.SpawnerData condorSpawnerData() {
        return new MobSpawnSettings.SpawnerData(CONDOR,net.minecraft.util.valueproviders.UniformInt.of(LEAST,MOST));
    }
}
