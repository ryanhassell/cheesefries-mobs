package org.realisticworldgen.fabric.fauna;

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
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetModel;

/** MORE FAUNA MF-B13 (design/more-fauna/reef_shark.md 4). The reef shark's entity type, spawn egg, column rules and stock row.
 *  {@link MoreFaunaContent}'s reef_shark slots call {@link #register()}, {@link #registerAttributes()} and
 *  {@link #registerSpawns()}, one line each.
 *
 *  <p>It is MISC like every stocked water animal of the small fauna: vanilla's spawner never rolls for it and no biome list
 *  holds it. The stock's row (in {@link MoreFaunaRows}, built by {@link #row}) puts up to four near a player, two at once,
 *  groups of 1 to 3, 12 to 32 blocks off; the row only joins the stock table once {@link MoreFaunaContent#live} lists the shark
 *  (its install card), and so nothing here changes a world while it is dark. */
public final class ReefSharkContent {
    private ReefSharkContent() {}
    public static final String ID="reef_shark";
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** The entity type and the egg, in a holder of their own: {@code EntityType.Builder.build} needs Minecraft's bootstrap, and the
     *  stock table ({@link MoreFaunaRows}) calls {@link #row()} when {@code SmallFaunaStock} loads, in tests that boot nothing.
     *  So this class holds only the pure rules, and the type is built the first time {@link #type()} is asked for. */
    private static final class Holder {
        /** .6 x .35 (the Z3 low body: the back .25 plus at most .1); the pup's own .25 x .2 is {@code ReefShark}'s dimensions. */
        static final EntityType<ReefShark> TYPE=EntityType.Builder.of(ReefShark::new,MobCategory.MISC)
                .sized(ReefShark.WIDTH,ReefShark.HEIGHT).eyeHeight(.2F).clientTrackingRange(8)
                .build(ResourceKey.create(Registries.ENTITY_TYPE,id(ID)));
        static final Item EGG=new SpawnEggItem(new Item.Properties()
                .setId(ResourceKey.create(Registries.ITEM,id(ID+"_spawn_egg"))).spawns(TYPE).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    }
    public static EntityType<ReefShark> type() {return Holder.TYPE;}
    public static Item spawnEgg() {return Holder.EGG;}

    // ---------------------------------------------------------------- the column rules (static, pure over the planet)

    /** The warm reef band: the sea 2 to 20 deep and coral-warm (thermal .25 or more), never the cold kelp-forest branch of
     *  {@link MobSpawns#reefKelpColumn}. */
    public static boolean reefSharkColumn(PlanetModel planet,int blockX,int blockZ) {
        var column=planet.column(blockX,blockZ);
        double depth=planet.config.seaLevel()-column.height();
        return reefSharkWater(depth,MobSpawns.thermal(planet,blockX,blockZ));
    }
    /** The column rule on its two numbers (the tests' fake field): 2 to 20 deep and thermal {@link MobSpawns#REEF_WARMEST_BAR} or
     *  more; the cold kelp-forest branch of {@link MobSpawns#reefKelp} is never taken. */
    public static boolean reefSharkWater(double depth,double thermal) {return MobSpawns.reefKelp(depth,thermal,false);}
    /** The block half: water here, the shark's column, not a kelp forest, and coral within three blocks. */
    public static boolean inReefSharkWater(LevelAccessor level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        if(planet==null||!level.getFluidState(pos).is(FluidTags.WATER)) return false;
        if(!reefSharkColumn(planet,pos.getX(),pos.getZ())) return false;
        if(level.getBiome(pos).is(FaunaBiomes.KELP_FOREST)) return false;
        return MobSpawns.inReefKelp(level,pos);
    }

    // ---------------------------------------------------------------- the stock row

    /** The stock row of the shark, written under its slot in {@link MoreFaunaRows}: shared water pool, at most 4 near a player,
     *  2 placed at once, groups of 1 to 3, put down 12 to 32 blocks off (they swim in rather than pop up beside you), any hours. */
    static SmallFaunaStock.Species row() {
        return MoreFaunaRows.row(ID,SmallFaunaStock.Pool.SHARED,SmallFaunaStock.Spot.WATER,ReefSharkContent::reefSharkColumn,
                ReefSharkContent::inReefSharkWater,SmallFaunaStock.Rules.ANY,4,2,1,3,12,32,0);
    }

    // ---------------------------------------------------------------- registration

    /** Called from {@link MoreFaunaContent#register()}. Idempotent: a test that boots the registries and registers again must
     *  not hit the frozen registry. */
    static void register() {
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id(ID))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id(ID),type());
        Registry.register(BuiltInRegistries.ITEM,id(ID+"_spawn_egg"),spawnEgg());
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->{
            if(MoreFaunaContent.live(ID)) entries.accept(spawnEgg());
        });
        SpawnPlacements.register(type(),SpawnPlacementTypes.IN_WATER,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,ReefShark::checkSpawnRules);
        MoreFaunaRows.bind(ID,type());
    }
    /** Called from {@link MoreFaunaContent#registerAttributes()}. */
    static void registerAttributes() {FabricDefaultAttributeRegistry.register(Holder.TYPE,ReefShark.createAttributes());}
    /** Called from {@link MoreFaunaContent#registerSpawns()}: nothing, because the shark is stocked by the small fauna stock, not
     *  by a biome spawn list (so a dark shark adds nothing to any biome, and a live one only through its stock row). */
    static void registerSpawns() {}
}
