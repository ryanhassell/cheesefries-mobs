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
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.StockBudget;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.Sediment;
import org.realisticworldgen.planet.TermiteMounds;

import java.util.List;

/** BIG FAUNA BF-B8 (1.0, 1.9, 2.5). The crocodile's entity type, spawn egg, registration, biome list and column rule. Called from
 *  {@link BigFaunaContent} (one line in each of its three methods).
 *
 *  <p>SPAWNING IS IN TWO LAYERS: the biome list is the coarse filter (the hot river and wooded biomes), and the real rule is
 *  {@link #crocRiverColumn}, read from the planet model at the column through {@link Crocodile#checkSpawnRules}. The land stock tops it up on the
 *  same rule (row "crocodile", 3 / 2 / 1-2 / 1 / FAR). At 1.45 wide it is a BIG body: one BIG pool. */
public final class CrocodileContent {
    private CrocodileContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** 1.45 wide, .45 tall (1.0, the Z3 low body). A creature, so it persists. */
    public static final EntityType<Crocodile> CROCODILE=EntityType.Builder.of(Crocodile::new,MobCategory.CREATURE)
            .sized(Crocodile.WIDE,Crocodile.TALL).eyeHeight(Crocodile.EYES).clientTrackingRange(10)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("crocodile")));
    public static final Item CROCODILE_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("crocodile_spawn_egg"))).spawnEgg(CROCODILE));

    /** The biome spawn: a lone one or a pair, scarce in the list; the land stock tops it up. */
    static final int WEIGHT=2,LEAST=1,MOST=2;
    /** The coarse filter: the hot rivers and the savanna and jungle that hold them. (Swamp and mangrove swamp are left to the land stock: both
     *  lists are already under half vanilla, and {@code SpawnTableTests} holds that line.) */
    static final List<ResourceKey<Biome>> BIOMES=List.of(Biomes.RIVER,Biomes.SAVANNA,Biomes.JUNGLE,Biomes.SPARSE_JUNGLE);

    /** The land stock's row (1.0): most, at once, group min and max. */
    public static final int STOCK_MOST=3,STOCK_AT_ONCE=2,STOCK_GROUP_MIN=1,STOCK_GROUP_MAX=2;

    // ---------------------------------------------------------------- the column rule

    /** Water this deep (blocks) within {@link #DEEP_WITHIN}, a bank within {@link #BANK_WITHIN}. */
    public static final double DEEP=1.5;
    public static final int DEEP_WITHIN=8,BANK_WITHIN=16;

    /** The rule's atoms, pure: a fresh margin (river bank, lake edge, marsh) in the warm or hot thermal band
     *  (over {@link MobSpawns#WARM_BAND}), with deep water close and a sand or gravel bank in reach. */
    public static boolean habitat(boolean freshMargin,double thermal,boolean deepWaterNear,boolean bankNear) {
        return freshMargin&&warmBand(thermal)&&deepWaterNear&&bankNear;
    }
    static boolean warmBand(double thermal) {return thermal>MobSpawns.WARM_BAND;}
    /** Whether a column holds water {@link #DEEP} deep: a river's carried water or a lake's surface over the ground. */
    public static boolean deepWater(PlanetModel.Sample column,int sea) {
        boolean river=Double.isFinite(column.riverWater())&&column.riverWater()>sea+1&&column.riverWater()-column.height()>=DEEP;
        boolean lake=Double.isFinite(column.water())&&column.water()>sea+.01&&column.water()-column.height()>=DEEP;
        return river||lake;
    }
    /** Whether a column's bed or bank is sand or gravel (what a bar is made of). */
    public static boolean bankSediment(Sediment sediment) {return sediment==Sediment.SAND||sediment==Sediment.GRAVEL;}

    /** A test of one column. */
    @FunctionalInterface public interface At {boolean at(int x,int z);}
    /** The centre and the 8 points of a ring {@code r} out: whether any passes. */
    public static boolean ring(int blockX,int blockZ,int r,At test) {
        if(test.at(blockX,blockZ)) return true;
        for(int i=0;i<8;i++) {
            double a=i*Math.PI/4;
            if(test.at(blockX+(int)Math.round(Math.cos(a)*r),blockZ+(int)Math.round(Math.sin(a)*r))) return true;
        }
        return false;
    }

    /** The rule on the planet model. Cheap clauses first (the fresh margin, the thermal band), then two rings of column reads. */
    public static boolean crocRiverColumn(PlanetModel planet,int blockX,int blockZ) {
        if(!MobSpawns.freshMarginColumn(planet,blockX,blockZ)) return false;
        double thermal=MobSpawns.thermal(planet,blockX,blockZ);
        if(!warmBand(thermal)) return false;
        boolean deep=deepWaterNear(planet,blockX,blockZ);
        if(!deep) return false;
        boolean bank=bankNear(planet,blockX,blockZ);
        return habitat(true,thermal,deep,bank);
    }
    // The rule's two ring clauses, shared by the rule above and by the census (BF-CENSUS-2).
    static boolean deepWaterNear(PlanetModel planet,int blockX,int blockZ) {
        int sea=planet.config.seaLevel();
        return ring(blockX,blockZ,DEEP_WITHIN,(x,z)->deepWater(planet.column(x,z),sea));
    }
    static boolean bankNear(PlanetModel planet,int blockX,int blockZ) {
        return ring(blockX,blockZ,BANK_WITHIN/2,(x,z)->bankSediment(planet.column(x,z).sediment()))
                ||ring(blockX,blockZ,BANK_WITHIN,(x,z)->bankSediment(planet.column(x,z).sediment()));
    }
    /** Census: the four clauses of {@link #crocRiverColumn}, in the order freshMargin, thermal, deepWater, bank. */
    static final String[] CLAUSES={"freshMargin","thermal>.13","deepWater","bank"};
    static boolean[] clauses(PlanetModel planet,int blockX,int blockZ) {
        return new boolean[] {MobSpawns.freshMarginColumn(planet,blockX,blockZ),
                warmBand(MobSpawns.thermal(planet,blockX,blockZ)),deepWaterNear(planet,blockX,blockZ),bankNear(planet,blockX,blockZ)};
    }
    /** The level-side form: free air over solid ground and the column rule. */
    public static boolean onCrocRiver(LevelAccessor level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        if(planet==null) return false;
        if(!level.getBlockState(pos).isAir()) return false;
        if(!level.getBlockState(pos.below()).isSolid()) return false;
        return crocRiverColumn(planet,pos.getX(),pos.getZ());
    }

    // ---------------------------------------------------------------- registration

    public static final net.minecraft.sounds.SoundEvent HISS=
            net.minecraft.sounds.SoundEvent.createVariableRangeEvent(id("mob.crocodile.hiss"));

    /** Called from {@link BigFaunaContent#register()}. */
    static void register() {
        // Register the hiss alongside the mob so the optional wildlife module owns its sound.
        // Idempotent: a test that boots the registries and then calls BigFaunaContent.register() again must not hit the frozen registry.
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id("crocodile"))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("crocodile"),CROCODILE);
        Registry.register(BuiltInRegistries.SOUND_EVENT,HISS.location(),HISS);
        Registry.register(BuiltInRegistries.ITEM,id("crocodile_spawn_egg"),CROCODILE_SPAWN_EGG);
        SpawnPlacements.register(CROCODILE,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,Crocodile::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(CROCODILE_SPAWN_EGG));
        // One BIG pool: the land stock's crocodiles, at most STOCK_MOST of them near one player.
    }
    /** Called from {@link BigFaunaContent#registerAttributes()}. */
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(CROCODILE,Crocodile.createAttributes());
    }
    /** Called from {@link BigFaunaContent#registerSpawns()} (the initializer only: Fabric's biome modification has no in-memory form). */
    static void registerSpawns() {
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(BIOMES),MobCategory.CREATURE,CROCODILE,WEIGHT,LEAST,MOST);
    }
    /** Named so a test can hold the spawner entry the biome list gives without loading the biome registry. */
    public static MobSpawnSettings.SpawnerData spawnerData() {
        return new MobSpawnSettings.SpawnerData(CROCODILE,net.minecraft.util.valueproviders.UniformInt.of(LEAST,MOST));
    }
}
