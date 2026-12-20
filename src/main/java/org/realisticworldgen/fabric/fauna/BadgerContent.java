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
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetModel;

import java.util.List;
import java.util.function.BiPredicate;

/** MORE FAUNA MF-B3 (badger.md 4). The badger's entity type, spawn egg, registration, biome list and column rule. Called from the three
 *  hub methods of {@link MoreFaunaContent} (one line each under {@code // SLOT badger (MF-B3)}).
 *
 *  <p>DARK UNTIL LIVE: the biome list and the creative-tab egg are gated on {@code MoreFaunaContent.live("badger")} (the install card
 *  MF-I3 lists the id); the land stock row in {@code LandStock.moreFauna()} gates itself. So nothing a player could meet changes today.
 *
 *  <p>SPAWNING IS IN TWO LAYERS, as every animal here does it: the biome list is the coarse filter, and the real rule is
 *  {@link #settColumn}, read from the planet model's own fields at the column through {@link Badger#checkSpawnRules}. Rule S (RUN1):
 *  the badger adds chunk-generation weight to {@code dappled_forest} only; the other five woods carry it through the stock row. */
public final class BadgerContent {
    private BadgerContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}
    public static final String ID="badger";

    /** .4 wide, .4 tall (the low-body clause: back .34 + .06), eyes at .3; a creature, so it persists. */
    public static final EntityType<Badger> BADGER=EntityType.Builder.of(Badger::new,MobCategory.CREATURE)
            .sized(.4F,.4F).eyeHeight(.3F).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id(ID)));
    public static final Item BADGER_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("badger_spawn_egg"))).spawns(BADGER).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** The biome spawn: weight 3, a group of 1 to 2 (badger.md 4). */
    static final int WEIGHT=3,LEAST=1,MOST=2;
    /** The one open list this card adds weight to (rule S). */
    static final List<ResourceKey<Biome>> BIOMES=List.of(Biomes.DAPPLED_FOREST);
    /** The land stock's row (badger.md 4): most 4, at once 3, group 2 to 3, spread 1, ring NEAR; hours ANY (a day group starts under). */
    public static final int STOCK_MOST=4,STOCK_AT_ONCE=3,STOCK_GROUP_MIN=2,STOCK_GROUP_MAX=3,STOCK_SPREAD=1;

    // ---------------------------------------------------------------- the column rule

    /** How far open foraging ground may lie from the column (blocks), on an 8-point ring: the wood edge. */
    public static final int EDGE_RING=24;
    /** The eight ring offsets at {@link #EDGE_RING}: the compass points and the diagonals. */
    public static final int[][] RING={{24,0},{-24,0},{0,24},{0,-24},{17,17},{17,-17},{-17,17},{-17,-17}};

    /** The sett's country, pure: broadleaf woodland, not the boreal end, wet enough for worms, and open foraging ground at the column
     *  or on the ring ({@code edge}). */
    public static boolean sett(boolean wood,double thermal,boolean worms,boolean edge) {
        return wood&&thermal>=MobSpawns.MEADOW_COLDEST&&worms&&edge;
    }
    /** The ring test on any column predicate: the column itself or any of the eight points at {@link #EDGE_RING}. */
    public static boolean edge(BiPredicate<Integer,Integer> open,int x,int z) {
        if(open.test(x,z)) return true;
        for(int[] o:RING) if(open.test(x+o[0],z+o[1])) return true;
        return false;
    }
    /** The rule on the planet model: nut wood, thermal at least {@code MEADOW_COLDEST}, worm ground, and a meadow or hedge at the column
     *  or on the ring. The cheap reads first, the ring (up to 16 reads) last. */
    public static boolean settColumn(PlanetModel planet,int blockX,int blockZ) {
        if(!MobSpawns.nutWoodColumn(planet,blockX,blockZ)) return false;
        if(MobSpawns.thermal(planet,blockX,blockZ)<MobSpawns.MEADOW_COLDEST) return false;
        if(!MobSpawns.wormGroundColumn(planet,blockX,blockZ)) return false;
        return edge((x,z)->MobSpawns.meadowColumn(planet,x,z)||MobSpawns.hedgeColumn(planet,x,z),blockX,blockZ);
    }
    /** The level-side form: standing room on a wood floor, and the column rule. */
    public static boolean inSett(LevelAccessor level,BlockPos pos) {
        var planet=MobSpawns.planet(level);
        return planet!=null&&MobSpawns.inNutWood(level,pos)&&settColumn(planet,pos.getX(),pos.getZ());
    }

    // ---------------------------------------------------------------- registration

    /** Called from {@link MoreFaunaContent#register()}. Idempotent: content classes are registered twice in some tests. */
    public static void register() {
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id(ID))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id(ID),BADGER);
        Registry.register(BuiltInRegistries.ITEM,id("badger_spawn_egg"),BADGER_SPAWN_EGG);
        SpawnPlacements.register(BADGER,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,Badger::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->{
            if(MoreFaunaContent.live(ID)) entries.accept(BADGER_SPAWN_EGG);
        });
    }
    /** Called from {@link MoreFaunaContent#registerAttributes()}. */
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(BADGER,Badger.createAttributes());
    }
    /** Called from {@link MoreFaunaContent#registerSpawns()} (the initializer only). Nothing is added while the badger is dark. */
    public static void registerSpawns() {
        if(!MoreFaunaContent.live(ID)) return;
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(BIOMES),MobCategory.CREATURE,BADGER,WEIGHT,LEAST,MOST);
    }
}
