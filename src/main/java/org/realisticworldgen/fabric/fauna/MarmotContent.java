package org.realisticworldgen.fabric.fauna;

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
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.Senses;
import org.realisticworldgen.fabric.mob.SentinelGoal;
import org.realisticworldgen.fabric.mob.SettGoal;
import org.realisticworldgen.planet.Ecoregions;
import org.realisticworldgen.planet.PlanetModel;

/** PF-D1c (design/prospecting-fauna/marmot.md). THE MARMOT'S CONTENT: its entity type, spawn egg, registration, the column rule (meadow, gravelly hills, patterned ground), and the rules
 *  it hands the shared goals ({@link SentinelGoal.Rules}, {@link SettGoal.Rules}). Registered from {@link BigFaunaContent} (one line each) and stocked by
 *  {@code LandStock}'s {@code marmot} row only: no {@code addSpawn}, so no biome list and no {@code SpawnTableTests} row is owed. */
public final class MarmotContent {
    private MarmotContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}
    public static final String ID="marmot";

    /** Hitbox (page): .5 x .4 on four feet; the pup is the game's age scale of that (its layer is already half, see MarmotRenderer). */
    public static final float WIDE=.5F,TALL=.4F,EYES=.32F;
    public static final EntityType<Marmot> MARMOT=EntityType.Builder.of(Marmot::new,MobCategory.CREATURE)
            .sized(WIDE,TALL).eyeHeight(EYES).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id(ID)));
    public static final Item MARMOT_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("marmot_spawn_egg"))).spawns(MARMOT).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** The land stock's row: most 8, 5 at once, groups of 3 to 5 within 3 blocks of the first, put down 16 to 32 away, by day. */
    public static final int STOCK_MOST=8,STOCK_AT_ONCE=5,STOCK_GROUP_MIN=3,STOCK_GROUP_MAX=5,STOCK_SPREAD=3;

    // ---------------------------------------------------------------- the column rule

    /** Gentle ground only: 25 degrees or less (tan 25). */
    public static final double MAX_SLOPE=Math.tan(Math.toRadians(25));
    /** The ecoregion step that emits {@code minecraft:meadow} ({@code EcoregionBiomes}: MONTANE_SCRUB from band 2; band 1 and under is snowy slopes). */
    public static boolean meadow(Ecoregions.Zone zone,int band) {return zone==Ecoregions.Zone.MONTANE_SCRUB&&band>=2;}
    /** The ecoregion step that emits {@code minecraft:windswept_gravelly_hills} ({@code EcoregionBiomes}: MONTANE_SNOW from band 3; below that is snowy slopes).
     *  {@code MarmotHabitatTests} pins both steps to {@code EcoregionBiomes.of} over every zone and band, so they cannot drift from the emitter. */
    public static boolean gravellyHills(Ecoregions.Zone zone,int band) {return zone==Ecoregions.Zone.MONTANE_SNOW&&band>=3;}
    /** A column is marmot country (PF-CENSUS-2: the three habitats the design page names, {@code marmot.md} "Habitat and spawn"): meadow, windswept gravelly hills,
     *  or patterned ground ({@code patterned}: the biome source's own claim, {@link #patterned}), on dry land and a gentle slope ({@code slopeTan}, rise over run). */
    public static boolean colony(Ecoregions.Zone zone,int band,boolean patterned,boolean land,boolean dry,double slopeTan) {
        return (meadow(zone,band)||gravellyHills(zone,band)||patterned)&&land&&dry&&slopeTan<=MAX_SLOPE;
    }
    /** The form for callers that have no patterned-ground answer: meadow and gravelly hills only. */
    public static boolean colony(Ecoregions.Zone zone,int band,boolean land,boolean dry,double slopeTan) {
        return colony(zone,band,false,land,dry,slopeTan);
    }
    /** The slope of a column, rise over run, from four neighbours 2 blocks out. */
    static double slope(PlanetModel planet,int x,int z) {
        double dx=planet.column(x+2,z).height()-planet.column(x-2,z).height(),dz=planet.column(x,z+2).height()-planet.column(x,z-2).height();
        return Math.hypot(dx,dz)/4;
    }
    /** Whether the biome source claims the column as patterned ground: the PRODUCTION predicate ({@code MobSpawns.landform}), never a copy. */
    static boolean patterned(PlanetModel planet,int blockX,int blockZ) {
        return MobSpawns.landform(planet,MobSpawns.Landform.PATTERNED_GROUND,blockX,blockZ);
    }
    /** {@code MarmotContent.colonyColumn} (page): meadow, gravelly hills or patterned ground, sky, slope 25 degrees or less, on the planet model. Cheap reads first. */
    public static boolean colonyColumn(PlanetModel planet,int blockX,int blockZ) {
        var column=planet.column(blockX,blockZ);
        if(column.height()<=planet.config.seaLevel()) return false;
        boolean dry=!(Double.isFinite(column.water())&&column.water()>column.height()-.5);
        if(!dry) return false;
        var region=planet.ecoregions().at(blockX,blockZ,column);
        if(!meadow(region.zone(),region.band())&&!gravellyHills(region.zone(),region.band())&&!patterned(planet,blockX,blockZ)) return false;
        return slope(planet,blockX,blockZ)<=MAX_SLOPE;
    }

    /** PF-CENSUS: the clauses of {@link #colonyColumn}, each asked on its own (land, dry, one of the three habitats, a gentle slope). Their conjunction is the rule
     *  ({@code PfHabitatClausesTests}); the census asks each alone and all-but-it, and {@link #habitats} splits the third. Reads every clause, so it is dearer than the rule. */
    static final String[] CLAUSE_NAMES={"land","dry","habitat","gentleSlope"};
    static boolean[] colonyClauses(PlanetModel planet,int blockX,int blockZ) {
        var column=planet.column(blockX,blockZ);
        boolean land=column.height()>planet.config.seaLevel();
        boolean dry=!(Double.isFinite(column.water())&&column.water()>column.height()-.5);
        var h=habitats(planet,blockX,blockZ,column);
        return new boolean[]{land,dry,h[0]||h[1]||h[2],slope(planet,blockX,blockZ)<=MAX_SLOPE};
    }
    /** PF-CENSUS: which habitat a column is: {meadow, gravelly hills, patterned ground}. */
    static boolean[] habitats(PlanetModel planet,int blockX,int blockZ,PlanetModel.Sample column) {
        var region=planet.ecoregions().at(blockX,blockZ,column);
        return new boolean[]{meadow(region.zone(),region.band()),gravellyHills(region.zone(),region.band()),patterned(planet,blockX,blockZ)};
    }

    // ---------------------------------------------------------------- the rules it hands the shared goals

    /** The post: one per colony on its centre, a grown adult by day, the nearest standable top within 6, a shift of 400 to 900 ticks and a rest of 600, the
     *  28-block lookout, the call at fear .8, an upright pose of 30 ticks, one call per threat per 200 ticks unless it comes 4 nearer. */
    public static SentinelGoal.Rules sentinelRules() {
        return new SentinelGoal.Rules(LooseSpots.POST,m->m instanceof Marmot k?k.colonyCentre():null,m->m instanceof Marmot k&&k.mayStandWatch(),
                6,Marmot::standable,400,900,0,600,new Senses.Perception(28,330,20,8,false),.8F,Marmot.WHISTLE_POSE,200,4);
    }
    /** The bolt to the mouth: holes are HIDE claims at 2 each; under on fear .6 or told within 40 ticks, in rain and in the cold ({@link Marmot#stay}); sinks in 6 ticks;
     *  under at least 100 ticks and until fear is below .25; then a peek of 40 to 80 ticks. The dash is 1.7. */
    public static SettGoal.Rules settRules() {
        return new SettGoal.Rules(LooseSpots.HIDE,LooseSpots.HIDE_CAPACITY).fear(.6F,.25F,40).sink(6,6,20).peek(40,80,.6F).minUnder(100).rain(true).speeds(1.0,1.7);
    }

    // ---------------------------------------------------------------- registration

    /** Called from {@link BigFaunaContent#register()}. Returns early when the type is already registered. */
    public static void register() {
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id(ID))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id(ID),MARMOT);
        Registry.register(BuiltInRegistries.ITEM,id("marmot_spawn_egg"),MARMOT_SPAWN_EGG);
        SpawnPlacements.register(MARMOT,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,Marmot::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(MARMOT_SPAWN_EGG));
    }
    /** Called from {@link BigFaunaContent#registerAttributes()}. */
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(MARMOT,Marmot.createAttributes());
    }
}
