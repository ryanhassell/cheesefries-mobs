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
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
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
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.season.Seasons;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.WhaleRoads;
import org.realisticworldgen.planet.season.SeasonCalendar;

import java.util.List;

/** MORE FAUNA MF-B11 (beluga.md 4). The beluga's entity type, spawn egg, registration, biome list and column rules. Called from
 *  {@link MoreFaunaContent} (one line under the beluga's SLOT in each of its three hub methods).
 *
 *  <p>SPAWNING IS IN TWO LAYERS, as the narwhal's is: the biome list is the coarse filter, and the real rule is read from the planet
 *  model at the column. It changes with the SEASON: in summer the pod fills the river mouths ({@link #mouthColumn}), the rest of the
 *  year the ice edge ({@link #iceEdgeColumn}); vanilla's despawning turns the population over, so a pod is found where the season
 *  puts it. The vanilla spawner is the narwhal's way (WATER_CREATURE {@link #WEIGHT} / {@link #LEAST}-{@link #MOST}); a calf
 *  comes in one group in three ({@link Beluga#groupHasCalf}). The animal is DARK until its install card lists it in
 *  {@link MoreFaunaContent#LIVE}: {@link #registerSpawns()} adds nothing and the egg is not in the creative tab before that. */
public final class BelugaContent {
    private BelugaContent() {}
    public static final String ID="beluga";
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** .9 x .9 (the critic, beluga.md 3): the 14-unit body fills the box within 3%, and the box passes a one-block hole. A bull is
     *  this at {@code Attributes.SCALE} 1.12; a calf has its own smaller box ({@link Beluga#CALF_BOX}). */
    public static final EntityType<Beluga> BELUGA=EntityType.Builder.of(Beluga::new,MobCategory.WATER_CREATURE)
            .sized(.9F,.9F).eyeHeight(.7F).clientTrackingRange(12)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id(ID)));
    public static final Item BELUGA_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("beluga_spawn_egg"))).spawns(BELUGA).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** The vanilla spawner entry: the narwhal's 6 / 3-6 plus two (8 / 3-6). "Fairly common near its habitat", never cut. */
    static final int WEIGHT=8,LEAST=3,MOST=6;
    /** The coarse filter: the narwhal's frozen sea and the cold ocean, and the rivers that reach it. */
    static final List<ResourceKey<Biome>> BIOMES=List.of(Biomes.FROZEN_OCEAN,Biomes.DEEP_FROZEN_OCEAN,Biomes.COLD_OCEAN,
            Biomes.DEEP_COLD_OCEAN,Biomes.RIVER,Biomes.FROZEN_RIVER);

    // ---------------------------------------------------------------- the column rules

    /** The summer mouth's water depth band (blocks of sea over the floor), the reach of the river-mouth ring, and the ice edge's
     *  least depth. The 14 overlaps the orca's 12 ({@link WhaleRoads#ORCA_DEEP}) by two: the edge is where both are. */
    public static final int MOUTH_LEAST=2,MOUTH_MOST=14,MOUTH_REACH=24,ICE_EDGE_LEAST=4;

    /** Summer water, pure: 2 to 14 deep, no warmer than the orca's limit ({@link WhaleRoads#ORCA_WARMEST}), and a river mouth at
     *  the column or on the 16-point ring {@code MOUTH_REACH} round it ({@link MobSpawns#mouthWithin}). */
    public static boolean mouthColumn(MobSpawns.ColumnTest estuaryAt,double depth,double temperature,int blockX,int blockZ) {
        if(depth<MOUTH_LEAST||depth>MOUTH_MOST) return false;
        if(temperature>WhaleRoads.ORCA_WARMEST) return false;
        return MobSpawns.mouthWithin(estuaryAt,blockX,blockZ,MOUTH_REACH);
    }
    /** {@link #mouthColumn(MobSpawns.ColumnTest,double,double,int,int)} on the planet model. */
    public static boolean mouthColumn(PlanetModel planet,int blockX,int blockZ) {
        var column=planet.column(blockX,blockZ);
        int sea=planet.config.seaLevel();
        if(column.height()>sea) return false;
        return mouthColumn((x,z)->MobSpawns.estuaryClause(planet.column(x,z),sea),sea-column.height(),column.temperature(),blockX,blockZ);
    }
    /** The rest of the year, pure: frozen sea ({@code frozenSea}) at least {@link #ICE_EDGE_LEAST} deep. */
    public static boolean iceEdgeColumn(boolean frozenSea,double depth) {return frozenSea&&depth>=ICE_EDGE_LEAST;}
    /** {@link #iceEdgeColumn(boolean,double)} on the planet model ({@link MobSpawns#frozenSeaColumn}). */
    public static boolean iceEdgeColumn(PlanetModel planet,int blockX,int blockZ) {
        int sea=planet.config.seaLevel();
        return iceEdgeColumn(MobSpawns.frozenSeaColumn(planet,blockX,blockZ),sea-planet.column(blockX,blockZ).height());
    }
    /** The season switch, pure: SUMMER reads the mouth, every other season the ice edge. */
    public static boolean spawnColumn(SeasonCalendar.Season season,boolean mouth,boolean iceEdge) {
        return season==SeasonCalendar.Season.SUMMER?mouth:iceEdge;
    }
    /** The level form: water at the block, then the season's column rule. */
    public static boolean inBelugaWater(LevelAccessor level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        if(planet==null) return false;
        if(!level.getFluidState(pos).is(FluidTags.WATER)) return false;
        var season=Seasons.season(level,pos);
        return season==SeasonCalendar.Season.SUMMER?mouthColumn(planet,pos.getX(),pos.getZ()):iceEdgeColumn(planet,pos.getX(),pos.getZ());
    }
    /** The spawn rule the placement registers. */
    public static boolean checkSpawnRules(EntityType<Beluga> type,LevelAccessor level,EntitySpawnReason reason,BlockPos pos,
                                          RandomSource random) {
        if(reason==EntitySpawnReason.SPAWN_ITEM_USE) return true;
        return inBelugaWater(level,pos);
    }

    // ---------------------------------------------------------------- registration

    /** Called from {@link MoreFaunaContent#register()}. Returns early when the type is already registered (content classes are
     *  registered twice in some tests). */
    public static void register() {
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id(ID))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id(ID),BELUGA);
        Registry.register(BuiltInRegistries.ITEM,id("beluga_spawn_egg"),BELUGA_SPAWN_EGG);
        SpawnPlacements.register(BELUGA,SpawnPlacementTypes.IN_WATER,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                BelugaContent::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->{
            if(MoreFaunaContent.live(ID)) entries.accept(BELUGA_SPAWN_EGG);
        });
    }
    /** Called from {@link MoreFaunaContent#registerAttributes()}. */
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(BELUGA,Beluga.createAttributes());
    }
    /** Called from {@link MoreFaunaContent#registerSpawns()} (the initializer only: Fabric's biome modification has no in-memory form).
     *  The only {@code addSpawn} of the animal, behind {@link MoreFaunaContent#live}: a dark beluga adds nothing to any biome list. */
    public static void registerSpawns() {
        if(!MoreFaunaContent.live(ID)) return;
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(BIOMES),MobCategory.WATER_CREATURE,BELUGA,WEIGHT,LEAST,MOST);
    }
}
