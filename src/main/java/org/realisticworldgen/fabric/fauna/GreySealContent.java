package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.StockBudget;
import org.realisticworldgen.planet.PlanetModel;

import java.util.List;

/** BIG FAUNA BF-B4 (1.0, 1.5, 2.5). The grey seal's entity type, spawn egg, registration, biome list and column rule. Called from
 *  {@link BigFaunaContent} (one line in each of its three methods).
 *
 *  <p>SPAWNING IS IN TWO LAYERS: the biome list is the coarse filter (cold shores and cold seas), and the real rule is
 *  {@link #sealCoastColumn}, read from the planet model at the column through {@link GreySeal#checkSpawnRules}. */
public final class GreySealContent {
    private GreySealContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** .9 wide, .6 tall: a dolphin's box, and a one-block gap lets it through (1.0). A creature, so it persists. */
    public static final EntityType<GreySeal> GREY_SEAL=EntityType.Builder.of(GreySeal::new,MobCategory.CREATURE)
            .sized(GreySeal.WIDE,GreySeal.TALL).eyeHeight(GreySeal.EYES).clientTrackingRange(10)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("grey_seal")));
    public static final Item GREY_SEAL_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("grey_seal_spawn_egg"))).spawns(GREY_SEAL).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** The biome spawn (1.0: 6 / 3-6): a colony of 3 to 6, common in the list; the land stock tops it up. */
    static final int WEIGHT=6,LEAST=3,MOST=6;
    /** The coarse filter: cold North-Atlantic-like shores and seas. Never {@code glacier} (a land ice biome) or {@code ice_shelf} (Antarctic). */
    static final List<ResourceKey<Biome>> BIOMES=List.of(Biomes.STONY_SHORE,Biomes.SNOWY_BEACH,Biomes.COLD_OCEAN,Biomes.DEEP_COLD_OCEAN,
            Biomes.FROZEN_OCEAN,Biomes.DEEP_FROZEN_OCEAN);

    /** The land stock's row (1.0): most, at once, group, spread, ring. */
    public static final int STOCK_MOST=6,STOCK_AT_ONCE=6,STOCK_GROUP_MIN=3,STOCK_GROUP_MAX=6;

    // ---------------------------------------------------------------- the column rule

    /** The sea's warm end for a grey seal, on the climate table's own scale: "cold to cool" ({@link MobSpawns#SEA_COLD} is .30, the
     *  warm end of the penguin's sea; {@link MobSpawns#SEA_WARM} .52 is a bait ball's). */
    public static final double SEA_COOLEST=-1.0,SEA_WARMEST=.40;

    /** The rule's atoms, pure: a shore column {@code above} the sea (0 to {@link MobSpawns#HAUL_OUT_TOP}), with a shore of any kind, over a
     *  sea of this temperature carrying a shoal of this productivity. */
    public static boolean habitat(double above,boolean shore,double seaTemperature,double productivity) {
        if(above<0||above>MobSpawns.HAUL_OUT_TOP||!shore) return false;
        return seaTemperature>=SEA_COOLEST&&seaTemperature<=SEA_WARMEST&&productivity>=MobSpawns.SHOAL;
    }
    /** The rule on the planet model: a shore within {@link MobSpawns#HAUL_OUT_TOP} of the sea, any sediment (the walrus's clam-bed clause
     *  is dropped: a seal eats fish), cold to cool water with a shoal in reach. */
    public static boolean sealCoastColumn(PlanetModel planet,int blockX,int blockZ) {
        double above=planet.column(blockX,blockZ).height()-planet.config.seaLevel();
        if(above<0||above>MobSpawns.HAUL_OUT_TOP) return false;
        return MobSpawns.seabirdStrandColumn(planet,blockX,blockZ,SEA_COOLEST,SEA_WARMEST);
    }
    /** The level-side form: free air over a solid top (the shore's stone, sand or gravel, or ice) and the column rule. */
    public static boolean onSealCoast(LevelAccessor level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        if(planet==null) return false;
        if(!level.getBlockState(pos).isAir()) return false;
        var under=level.getBlockState(pos.below());
        if(!MobSpawns.shoreGround(under)&&!under.is(BlockTags.ICE)&&!under.is(BlockTags.SNOW)) return false;
        return sealCoastColumn(planet,pos.getX(),pos.getZ());
    }

    // Vanilla ground placement bars seals from ordinary ice. Only admit a sea-ice
    // landing with a direct slide into the two-deep water TakeToWaterGoal needs.
    private static final SpawnPlacementType SEAL_GROUND=new SpawnPlacementType() {
        @Override public BlockPos adjustSpawnPosition(LevelReader level,BlockPos pos) {
            return SpawnPlacementTypes.ON_GROUND.adjustSpawnPosition(level,pos);
        }
        @Override public boolean isSpawnPositionOk(LevelReader level,BlockPos pos,EntityType<?> type) {
            if(!level.hasChunkAt(pos))return false;
            if(SpawnPlacementTypes.ON_GROUND.isSpawnPositionOk(level,pos,type))return true;
            int sea=level.getSeaLevel();
            if(type!=GREY_SEAL||pos.getY()<sea||pos.getY()>sea+1||!level.getWorldBorder().isWithinBounds(pos)
                    ||!level.getBlockState(pos.below()).is(Blocks.ICE)||!source(level.getBlockState(pos.below(2)))
                    ||!level.getBlockState(pos).isAir()||!level.getBlockState(pos.above()).isAir())return false;
            for(var side:Direction.Plane.HORIZONTAL) {
                var edge=pos.relative(side);
                // At SPAWN even a visible neighbouring chunk is outside the generation read area.
                if(!(level instanceof ServerLevel)&&ChunkPos.pack(edge)!=ChunkPos.pack(pos))continue;
                if(level.hasChunkAt(edge)&&level.getWorldBorder().isWithinBounds(edge)
                        &&level.getBlockState(edge).isAir()&&source(level.getBlockState(edge.below()))
                        &&source(level.getBlockState(edge.below(2))))return true;
            }
            return false;
        }
    };

    private static boolean source(BlockState state) {
        return state.is(Blocks.WATER)&&state.getFluidState().isSource();
    }

    // ---------------------------------------------------------------- registration

    /** Called from {@link BigFaunaContent#register()}. */
    static void register() {
        // Idempotent: a test that boots the registries and then calls BigFaunaContent.register() again must not hit the frozen registry.
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id("grey_seal"))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("grey_seal"),GREY_SEAL);
        Registry.register(BuiltInRegistries.ITEM,id("grey_seal_spawn_egg"),GREY_SEAL_SPAWN_EGG);
        SpawnPlacements.register(GREY_SEAL,SEAL_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,GreySeal::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(GREY_SEAL_SPAWN_EGG));
        // One BIG pool: the land stock's seals, at most STOCK_MOST of them near one player.
    }
    /** Called from {@link BigFaunaContent#registerAttributes()}. */
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(GREY_SEAL,GreySeal.createAttributes());
    }
    /** Called from {@link BigFaunaContent#registerSpawns()} (the initializer only: Fabric's biome modification has no in-memory form). */
    static void registerSpawns() {
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(BIOMES),MobCategory.CREATURE,GREY_SEAL,WEIGHT,LEAST,MOST);
    }
    /** Named so a test can hold the spawner entry the biome list gives without loading the biome registry. */
    public static MobSpawnSettings.SpawnerData sealSpawnerData() {
        return new MobSpawnSettings.SpawnerData(GREY_SEAL,net.minecraft.util.valueproviders.UniformInt.of(LEAST,MOST));
    }
}
