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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;
import org.realisticworldgen.fabric.FoodRules;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.fauna.SmallFaunaStock.Rules;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.WhaleRoads;

/** MORE FAUNA MF-B15 (design/more-fauna/anglerfish.md 3, 4, 7). The anglerfish's entity type, its spawn egg, its three items
 *  (raw, cooked, bucket), its column rule and its
 *  block rule. {@link MoreFaunaContent} calls {@link #register()}, {@link #registerAttributes()} and {@link #registerSpawns()}
 *  from its anglerfish SLOT lines.
 *
 *  <p><b>Dark until installed.</b> Nothing a player could meet is on until MF-I15 lists {@code anglerfish} in
 *  {@link MoreFaunaContent#LIVE}: the stock row sits in {@link MoreFaunaRows} (the table only takes live rows) and the egg, the
 *  food and the bucket reach the creative tabs only when {@link MoreFaunaContent#live} says so.
 *
 *  <p><b>Where.</b> {@link #darkSeaColumn}: the open deep ocean ({@link WhaleRoads#road}) 34 or more under the sea
 *  ({@link MobSpawns#ISOPOD_DEEP}), or the floor of a vent field or brine pool ({@link MobSpawns#isopodFloorColumn}). Not under sea
 *  ice, not in a fjord, sound or lagoon (the road's own refusals), not on the shelf. {@link #inDarkWater}: water 15 cells deep over the
 *  cell and 3 under it (midwater). There is NO {@code addSpawn}: the stock puts it down. */
public final class AnglerfishContent {
    private AnglerfishContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** .4 by .3 (the design's 3): cod-length, the head's depth. MISC like every stocked animal, tracked 8 chunks. */
    public static final EntityType<Anglerfish> ANGLERFISH=EntityType.Builder.of(Anglerfish::new,MobCategory.MISC)
            .sized(Anglerfish.WIDTH,Anglerfish.HEIGHT).eyeHeight(.2F).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("anglerfish")));
    public static final Item ANGLERFISH_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("anglerfish_spawn_egg"))).spawns(ANGLERFISH).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    /** Food as the herring's: raw 2 and .1, cooked 5 and .6. */
    public static final Item RAW_ANGLERFISH=new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("raw_anglerfish")))
            .food(FoodRules.plain(2, .1F)));
    public static final Item COOKED_ANGLERFISH=new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("cooked_anglerfish")))
            .food(FoodRules.plain(5, .6F)));
    /** Vanilla's own mob bucket: the fish comes back as it left (and glows in the aquarium); a bucketed one stays. */
    public static final Item BUCKET_OF_ANGLERFISH=new MobBucketItem(ANGLERFISH,Fluids.WATER,SoundEvents.BUCKET_EMPTY_FISH,
            new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("bucket_of_anglerfish"))).stacksTo(1));

    // ---------------------------------------------------------------- the column rule (pure, on a fake field)

    /** What the column rule asks of the world, so a test can answer it without a planet. Each answer is for one block column. */
    public interface Field {
        /** {@link WhaleRoads#road}: open sea, deep enough to swim, unfrozen, not in a fjord, sound or lagoon. */
        boolean road(int x,int z);
        /** Metres of water over the floor. */
        double depth(int x,int z);
        /** {@link MobSpawns#isopodFloorColumn}: over a vent field or round a brine pool. */
        boolean floorFeature(int x,int z);
    }

    /** THE COLUMN RULE, pure: the open deep ocean at least {@link MobSpawns#ISOPOD_DEEP} deep, or a vent field or brine pool's floor. */
    public static boolean darkSeaColumn(Field field,int x,int z) {
        if(field.road(x,z)&&field.depth(x,z)>=MobSpawns.ISOPOD_DEEP) return true;
        return field.floorFeature(x,z);
    }
    /** The column rule on the planet: the road and the depth read the model's column once. */
    public static boolean darkSeaColumn(PlanetModel planet,int x,int z) {
        return darkSeaColumn(new Field() {
            private PlanetModel.Sample column;
            private PlanetModel.Sample column() {if(column==null) column=planet.column(x,z);return column;}
            @Override public boolean road(int bx,int bz) {return WhaleRoads.road(planet,column(),bx,bz);}
            @Override public double depth(int bx,int bz) {return planet.config.seaLevel()-column().height();}
            @Override public boolean floorFeature(int bx,int bz) {return MobSpawns.isopodFloorColumn(planet,bx,bz);}
        },x,z);
    }

    // ---------------------------------------------------------------- the block rule

    /** THE BLOCK RULE, pure on a column: {@code water.test(dy)} says whether the cell {@code dy} blocks above (positive) or under
     *  (negative) the candidate holds water. Water at the cell, {@link AnglerfishRules#DARK_BELOW} cells of it over it (dark) and
     *  {@link AnglerfishRules#OFF_BED} under it (midwater). Bounded: at most 15 reads up and 3 down. */
    public static boolean inDarkWater(java.util.function.IntPredicate water) {
        if(!water.test(0)) return false;
        int above=0;
        while(above<AnglerfishRules.DARK_BELOW&&water.test(above+1)) above++;
        int below=0;
        while(below<AnglerfishRules.OFF_BED&&water.test(-(below+1))) below++;
        return AnglerfishRules.inBand(above,below);
    }
    /** The same in the game, at a block. */
    public static boolean inDarkWater(net.minecraft.world.level.LevelReader level,BlockPos pos) {
        var cursor=new BlockPos.MutableBlockPos();
        return inDarkWater(dy->Rules.water(level,cursor.set(pos.getX(),pos.getY()+dy,pos.getZ())));
    }

    // ---------------------------------------------------------------- registration

    /** Called from {@code MoreFaunaContent.register()}. Idempotent: a test that boots the registries and registers twice must not hit
     *  the frozen registry. */
    static void register() {
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id("anglerfish"))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("anglerfish"),ANGLERFISH);
        Registry.register(BuiltInRegistries.ITEM,id("anglerfish_spawn_egg"),ANGLERFISH_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("raw_anglerfish"),RAW_ANGLERFISH);
        Registry.register(BuiltInRegistries.ITEM,id("cooked_anglerfish"),COOKED_ANGLERFISH);
        Registry.register(BuiltInRegistries.ITEM,id("bucket_of_anglerfish"),BUCKET_OF_ANGLERFISH);
        // The tabs show the animal's things only once it is on (MoreFaunaContent.LIVE); the lambdas run when the tab is built.
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries->{
            if(MoreFaunaContent.live("anglerfish")) entries.accept(BUCKET_OF_ANGLERFISH);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(entries->{
            if(MoreFaunaContent.live("anglerfish")) {entries.accept(RAW_ANGLERFISH);entries.accept(COOKED_ANGLERFISH);}
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->{
            if(MoreFaunaContent.live("anglerfish")) entries.accept(ANGLERFISH_SPAWN_EGG);
        });
        // An egg or a bucket puts it in any water; the stock has its own rules (the table row).
        SpawnPlacements.register(ANGLERFISH,SpawnPlacementTypes.IN_WATER,Heightmap.Types.OCEAN_FLOOR,Anglerfish::checkSpawnRules);
        // The stock row (MoreFaunaRows, live only once installed) is bound to the type, live or dark.
        MoreFaunaRows.bind("anglerfish",ANGLERFISH);
    }
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(ANGLERFISH,Anglerfish.createAttributes());
    }
    /** The anglerfish has no {@code addSpawn}: the water stock puts it down (design 4: "No addSpawn, so no SpawnTableTests row"). */
    static void registerSpawns() {}
}
