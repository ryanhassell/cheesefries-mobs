package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.RiverFlow;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock.Pool;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock.Rules;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock.Species;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock.Spot;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.Freezing;
import org.realisticworldgen.planet.PlacerGold;
import org.realisticworldgen.planet.PlacerTraps;
import org.realisticworldgen.planet.PlanetModel;

/** PF-W1B and PF-W1I. THE DIPPER CONTENT: its registration (entity, spawn egg, stock row), the column rule of the stream it works and the
 *  block half of the stock row. The riffle rule itself is {@link DipperForage#forage}; this class only asks it of a column.
 *
 *  THE COLUMN RULE ({@link #stream}): the river water over a column the forage rule accepts ({@link PlacerGold#wet}: no lake, no sea).
 *  It is read BY WATER, not by biome id: the mod emits {@code clear_river}, {@code muddy_river}, {@code blackwater_river} and
 *  {@code meltwater_river} as well as {@code minecraft:river}, and a muddy or blackwater reach drops out through the slack and grain rule.
 *  It calls neither the gold rule's {@code at} nor its {@code evaluate} (both return null under the gold floor, which would point at gold).
 *  The traps adapter is held through {@code model.deriveOnce}, never built per call.
 *
 *  THE STOCK ROW: a PAIR (group 2) of the shared small fauna land pool, one pair per territory (at most 2 within
 *  {@link DipperForage#TERRITORY} blocks), by day, on the water surface over a column the rule accepts, with water 1 to 2 deep running at
 *  the free stream the brook trout holds in ({@link BrookTroutRules#HOLD_FLOW}). The row belongs to the shared pool of 32 land bodies of
 *  {@code SmallFaunaBudget}: it raises no cap ({@code StockBudget.BODIES_MAX}, {@code COST_MAX} and {@code CELL_READS_MAX} stand; the
 *  last is 5 columns per LAND STOCK row and this is a small fauna row). */
public final class DipperContent {
    private DipperContent() {}

    /** [p] Cool to temperate: the climate band (the mod's thermal index) in which dippers are put down. */
    public static final double COLDEST=-.30,WARMEST=.30;
    /** A pair: two birds, and no more than two within a territory. */
    public static final int PAIR=2;

    // ---------------------------------------------------------------- the column rule

    /** The traps adapter of a planet, built once. */
    private record Held(PlacerTraps traps) {}
    static PlacerTraps traps(PlanetModel model) {return model.deriveOnce(Held.class,()->new Held(PlacerTraps.of(model))).traps();}

    /** The river water over a riffle of a stony, not slack reach. No gold is read. */
    public static boolean stream(PlanetModel model,int x,int z) {
        var sample=model.column(x,z);
        if(!PlacerGold.wet(model,sample)) return false;
        return DipperForage.forage(traps(model).at(x,z,sample));
    }
    /** PF-CENSUS: the clauses of {@link #streamColumn} each on its own: river water, then the three forage clauses ({@link DipperForage#clauses}), then the
     *  climate's two halves (the water moves, the thermal band). Their conjunction is the stock row's column rule ({@code PfHabitatClausesTests}). */
    static final String[] CLAUSE_NAMES={"riverWater","riffleOrGravel","notSlack","grain","unfrozen","thermalBand"};
    static boolean[] streamClauses(PlanetModel model,int x,int z) {
        var sample=model.column(x,z);
        boolean wet=PlacerGold.wet(model,sample);
        var forage=DipperForage.clauses(wet?traps(model).at(x,z,sample):null);
        double thermal=MobSpawns.thermal(model,x,z);
        return new boolean[]{wet,forage[0],forage[1],forage[2],sample.temperature()>Freezing.MOVING_WATER,thermal>=COLDEST&&thermal<=WARMEST};
    }
    /** Whether a climate holds dippers: the water moves (is not frozen) and the thermal index is cool to temperate. Pure. */
    public static boolean climate(double thermal,double temperature) {
        return temperature>Freezing.MOVING_WATER&&thermal>=COLDEST&&thermal<=WARMEST;
    }
    /** The stock row's column rule. */
    public static boolean streamColumn(PlanetModel model,int x,int z) {
        return climate(MobSpawns.thermal(model,x,z),model.column(x,z).temperature())&&stream(model,x,z);
    }
    /** The reader the forage search is given at spawn: one model read per column, the climate left to the stock. */
    public static DipperForage.Reader reader(PlanetModel model) {return (x,z)->stream(model,x,z);}

    // ---------------------------------------------------------------- the block half

    /** Pure: whether a free stream (blocks per tick) is the running water the brook trout holds in. */
    public static boolean runs(double speed) {return BrookTroutRules.holds(speed);}
    /** Water 1 to 2 deep, running, under the cell {@code pos} (the surface plus one, where the stock puts a land animal over water). */
    public static boolean inStream(ServerLevel level,BlockPos pos) {
        var water=pos.below();
        if(!Rules.water(level,water)||!Rules.depthIn(level,water,1,2)) return false;
        var flow=RiverFlow.velocity(level,water);
        return flow!=null&&runs(Math.hypot(flow.x,flow.z));
    }
    /** The stock row: a pair, one pair per territory. */
    public static Species row() {
        return new Species("dipper","dipper",MobCategory.MISC,Pool.SHARED,Spot.LAND,DipperContent::streamColumn,DipperContent::inStream,Rules.DAY,
                PAIR,PAIR,PAIR,PAIR,SmallFaunaStock.NEAREST,SmallFaunaStock.STOCK_RADIUS,DipperForage.TERRITORY);
    }

    // ---------------------------------------------------------------- registration

    /** The hitbox of the picked look: .3 x .3 (the young are drawn at the game's baby scale). */
    public static final EntityType<Dipper> DIPPER=EntityType.Builder.of(Dipper::new,MobCategory.MISC)
            .sized(.3F,.3F).eyeHeight(.25F).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"dipper")));
    public static final Item DIPPER_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,"dipper_spawn_egg"))).spawns(DIPPER).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    public static void register() {
        var ns=RealisticWorldgen.ID;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,Identifier.fromNamespaceAndPath(ns,"dipper"),DIPPER);
        Registry.register(BuiltInRegistries.ITEM,Identifier.fromNamespaceAndPath(ns,"dipper_spawn_egg"),DIPPER_SPAWN_EGG);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(DIPPER_SPAWN_EGG));
        // Put down by the stock on a riffle by day; an egg, a command or a hatch may put it anywhere.
        SpawnPlacements.register(DIPPER,SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,Dipper::checkSpawnRules);
        SmallFaunaStock.bind("dipper",DIPPER);
    }
    public static void registerAttributes() {FabricDefaultAttributeRegistry.register(DIPPER,Dipper.createAttributes());}
}
