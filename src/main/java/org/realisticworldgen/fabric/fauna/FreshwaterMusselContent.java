package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.RiverFlow;
import org.realisticworldgen.fabric.RockContent;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock.Rules;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.MobSpawns.CrayfishWater;
import org.realisticworldgen.fabric.mob.MobSpawns.Pond;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.RiverFlowLaw.SpeedClass;
import org.realisticworldgen.planet.Sediment;

import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;

/** MORE FAUNA MF-B19 (freshwater_mussel.md 4, 7). The freshwater mussel's type (a {@link Crawler}, .3 by .2, MISC), its spawn egg,
 *  the freshwater pearl, its column rule and its block rule. The stock row is {@code MoreFaunaRows}' (under its SLOT); the
 *  budget pool is {@code SmallFaunaStock.Pool.MUSSELS}.
 *
 *  <p>COLUMN RULE ({@link #musselKind}, pure over a column so a test builds one by hand). PEARL: a river channel with a gravel or
 *  sand bed in the brook trout's own cold stream ({@code MobSpawns.coldStreamColumn}: a cold river bank with a RUN current within
 *  reach, where the host fish are). SWAN: a lake, or a river with no run within reach, in the perch's thermal band, on sand, gravel
 *  or silt. Never an organic, clay, volcanic, carbonate or evaporite bed, never frozen, never the sea (all inside
 *  {@code MobSpawns.crayfishWaterKind}).
 *
 *  <p>BLOCK RULE ({@link #acceptable}): water 1 to 4 deep over a gravel or sand bed, not in rapids (a class under FAST: they
 *  scour), inside a {@link MusselBeds} patch.
 *
 *  <p>DARK until MF-I19 lists the id in {@code MoreFaunaContent.LIVE}: the stock row is not in the table, and the egg and the pearl
 *  are not in a creative tab. */
public final class FreshwaterMusselContent {
    private FreshwaterMusselContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** The id of the animal (its registry path, its FoodWeb id's path and its stock row's id). */
    public static final String ID="freshwater_mussel";
    /** The pearl kind and the swan kind, or none: the column rule's answer. */
    public enum Kind {NONE,PEARL,SWAN}
    /** The stock row: at most {@link SmallFaunaBudget#MUSSELS} within 32 blocks (the design says 24; 11 is what fits
     *  {@code StockBudget.BODIES_MAX} beside everything else on main), 8 at a look, groups of 4 to 8. */
    public static final int MOST=SmallFaunaBudget.MUSSELS,AT_ONCE=8,GROUP_MIN=4,GROUP_MAX=8;
    /** Water depth of a bed, cells. */
    public static final int DEPTH_LEAST=1,DEPTH_MOST=4;

    public static final EntityType<FreshwaterMussel> FRESHWATER_MUSSEL=Crawler.<FreshwaterMussel>typeBuilder(FreshwaterMussel::new,.3F,.2F)
            .build(Crawler.typeKey(ID));
    public static final Item FRESHWATER_MUSSEL_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("freshwater_mussel_spawn_egg"))).spawns(FRESHWATER_MUSSEL).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    /** The pearl a player gets for opening one (a beacon payment: {@code data/minecraft/tags/item/beacon_payment_items.json}). */
    public static final Item FRESHWATER_PEARL=new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("freshwater_pearl"))));

    // ---------------------------------------------------------------- the column rule

    /** The kind of a column from what the model says of it. Pure; the three suppliers are asked only when needed. */
    public static Kind kind(CrayfishWater water,Sediment sediment,DoubleSupplier thermal,BooleanSupplier coldStream,BooleanSupplier runNear) {
        if(water!=CrayfishWater.RIVER&&water!=CrayfishWater.LAKE) return Kind.NONE;
        boolean coarse=sediment==Sediment.GRAVEL||sediment==Sediment.SAND;
        if(water==CrayfishWater.RIVER&&coarse&&coldStream.getAsBoolean()) return Kind.PEARL;
        boolean softOk=coarse||sediment==Sediment.SILT;
        if(!softOk) return Kind.NONE;
        boolean swanWater=water==CrayfishWater.LAKE||!runNear.getAsBoolean();
        return swanWater&&Pond.PERCH.holds(thermal.getAsDouble())?Kind.SWAN:Kind.NONE;
    }
    /** The kind of a column sample: the water the model's own rule finds in it (frozen water and the sea are none) and its bed. */
    public static Kind kind(PlanetModel.Sample column,int sea,DoubleSupplier thermal,BooleanSupplier coldStream,BooleanSupplier runNear) {
        return kind(MobSpawns.crayfishWaterKind(column,sea),column.sediment(),thermal,coldStream,runNear);
    }
    /** The kind at a block column of a planet. */
    public static Kind musselKind(PlanetModel planet,int x,int z) {
        return kind(planet.column(x,z),planet.config.seaLevel(),()->MobSpawns.thermal(planet,x,z),
                ()->MobSpawns.coldStreamColumn(planet,x,z),()->MobSpawns.runWithin(planet,x,z));
    }
    /** The stock row's column rule: some kind lives here. */
    public static boolean musselColumn(PlanetModel planet,int x,int z) {return musselKind(planet,x,z)!=Kind.NONE;}
    /** The kind a mussel put down at {@code pos} is: the column's, the pearl kind where the model has no opinion. */
    public static Kind kindAt(Level level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        if(planet==null) return Kind.PEARL;
        var kind=musselKind(planet,pos.getX(),pos.getZ());
        return kind==Kind.NONE?Kind.PEARL:kind;
    }

    // ---------------------------------------------------------------- the block rule

    /** The bed a mussel stands in: gravel, sand or the mod's gravels. */
    public static boolean bedBlock(BlockState state) {
        return state.is(Blocks.GRAVEL)||state.is(BlockTags.SAND)||state.is(RockContent.GRAVELS_TAG);
    }
    /** Whether a cell takes a mussel, from what was read of it. Pure. {@code flowSpeed} is the live river flow there in blocks a
     *  tick (0 where there is none); a class of {@code FAST} or more is a scoured bed. */
    public static boolean acceptable(boolean water,int depth,double flowSpeed,boolean coarseBed,boolean inBed) {
        return water&&depth>=DEPTH_LEAST&&depth<=DEPTH_MOST&&flowSpeed<SpeedClass.FAST.min&&coarseBed&&inBed;
    }
    /** The stock row's block rule. */
    public static boolean musselBlock(ServerLevel level,BlockPos pos) {
        if(!Rules.water(level,pos)) return false;
        var flow=RiverFlow.velocity(level,pos);
        double speed=flow==null?0:Math.hypot(flow.x,flow.z);
        return acceptable(true,Rules.depth(level,pos,DEPTH_MOST+1),speed,Rules.bedIs(level,pos,FreshwaterMusselContent::bedBlock),
                MusselBeds.inBed(level.getSeed(),pos.getX(),pos.getZ()));
    }

    // ---------------------------------------------------------------- registration

    /** Called from {@code MoreFaunaContent.register()}. */
    static void register() {
        // Idempotent: a test that boots the registries and then calls the hub again must not hit the frozen registry.
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id(ID))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id(ID),FRESHWATER_MUSSEL);
        Registry.register(BuiltInRegistries.ITEM,id("freshwater_mussel_spawn_egg"),FRESHWATER_MUSSEL_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("freshwater_pearl"),FRESHWATER_PEARL);
        // dark until the install card lists the animal: the egg and the pearl are in no tab
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->{
            if(MoreFaunaContent.live(ID)) entries.accept(FRESHWATER_MUSSEL_SPAWN_EGG);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS).register(entries->{
            if(MoreFaunaContent.live(ID)) entries.accept(FRESHWATER_PEARL);
        });
        // the stock row is MoreFaunaRows', live or dark; the budget pool is SmallFaunaBudget's
        MoreFaunaRows.bind(ID,FRESHWATER_MUSSEL);
    }
}
