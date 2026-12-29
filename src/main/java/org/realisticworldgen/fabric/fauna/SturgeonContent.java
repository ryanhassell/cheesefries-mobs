package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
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
import net.minecraft.world.level.storage.loot.LootTable;
import org.realisticworldgen.fabric.FoodRules;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.RiverEntityCurrent;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.fabric.mob.OtterPrey;
import org.realisticworldgen.planet.Freezing;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.SalmonRuns;
import org.realisticworldgen.planet.SodaLakes;

/** MORE FAUNA MF-B17 (design/more-fauna/sturgeon.md 3, 4 and 7). The sturgeon's entity type, spawn egg, foods and bucket, its two
 *  column rules, and the lines that put it in the game: the registry, the river's push on it, the stock's rows
 *  ({@code MoreFaunaRows}' two sturgeon slots), the fishing table. {@code MoreFaunaContent}'s sturgeon slots call
 *  {@link #register()}, {@link #registerAttributes()} and {@link #registerSpawns()}, one line each.
 *
 *  <p>The animal is DARK until its install card lists it in {@code MoreFaunaContent.LIVE}: its stock rows are in
 *  {@code MoreFaunaRows.ROWS} (the table takes live rows only), its egg, foods and bucket stay out of the creative tabs, and the
 *  fishing table takes its two catches only when it is live. It has NO biome spawn list (water animals go through the stock's
 *  column rules), so {@link #registerSpawns()} adds nothing to any biome. The three item models point at vanilla's salmon sprites
 *  until MF-A17 draws them. */
public final class SturgeonContent {
    private SturgeonContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** .6 by .3 at scale 1 (sturgeon.md 3); the SCALE attribute grows it (an old one is 1.6 to 2.0). */
    public static final EntityType<Sturgeon> STURGEON=EntityType.Builder.of(Sturgeon::new,MobCategory.MISC)
            .sized(SturgeonRules.WIDTH,SturgeonRules.HEIGHT).eyeHeight(.15F).clientTrackingRange(5)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("sturgeon")));
    public static final Item STURGEON_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("sturgeon_spawn_egg"))).spawns(STURGEON).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    /** Food as raw and cooked salmon (2 and .1, 6 and .8; NOT VERIFIED: the 26.3 values). */
    public static final Item RAW_STURGEON=new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("raw_sturgeon")))
            .food(FoodRules.plain(2, .1F)));
    public static final Item COOKED_STURGEON=new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("cooked_sturgeon")))
            .food(FoodRules.plain(6, .8F)));
    /** Vanilla's own mob bucket; only a sturgeon under scale .9 goes in. */
    public static final Item BUCKET_OF_STURGEON=new MobBucketItem(STURGEON,Fluids.WATER,SoundEvents.BUCKET_EMPTY_FISH,
            new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("bucket_of_sturgeon"))).stacksTo(1));

    /** An old one's own loot table: 3 to 5 raw sturgeon. */
    public static final ResourceKey<LootTable> OLD_LOOT=ResourceKey.create(Registries.LOOT_TABLE,id("entities/sturgeon_old"));
    /** A sturgeon of scale 1 or more (not old): 2 raw sturgeon. */
    public static final ResourceKey<LootTable> LARGE_LOOT=ResourceKey.create(Registries.LOOT_TABLE,id("entities/sturgeon_large"));
    /** Ticks an otter would take to eat one (no hunter lists it; the number is for the raw registry). */
    public static final int OTTER_EAT_TICKS=140;

    /** Called from {@link MoreFaunaContent#register()}. Returns early when the type is already registered (content classes are
     *  registered twice in some tests). */
    static void register() {
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id("sturgeon"))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("sturgeon"),STURGEON);
        Registry.register(BuiltInRegistries.ITEM,id("sturgeon_spawn_egg"),STURGEON_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("raw_sturgeon"),RAW_STURGEON);
        Registry.register(BuiltInRegistries.ITEM,id("cooked_sturgeon"),COOKED_STURGEON);
        Registry.register(BuiltInRegistries.ITEM,id("bucket_of_sturgeon"),BUCKET_OF_STURGEON);
        // Dark until installed: nothing a player could pick up appears in a creative tab before the install card lists the id.
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries->{
            if(MoreFaunaContent.live("sturgeon")) entries.accept(BUCKET_OF_STURGEON);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(entries->{
            if(MoreFaunaContent.live("sturgeon")) {entries.accept(RAW_STURGEON);entries.accept(COOKED_STURGEON);}
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->{
            if(MoreFaunaContent.live("sturgeon")) entries.accept(STURGEON_SPAWN_EGG);
        });
        // An egg or a bucket puts it in any water; the stock has its own rules (the rows).
        SpawnPlacements.register(STURGEON,SpawnPlacementTypes.IN_WATER,Heightmap.Types.OCEAN_FLOOR,Sturgeon::checkSpawnRules);
        // The river moves it like an open-water fish's heavy cousin.
        RiverEntityCurrent.registerCoupling(entity->entity instanceof Sturgeon?SturgeonRules.COUPLING:Double.NaN);
        // An otter that catches one would hold THIS raw sturgeon; no hunter lists it (the food web's rows), so it never does.
        OtterPrey.registerRaw(FoodWeb.STURGEON,RAW_STURGEON,OTTER_EAT_TICKS);
        // The stock's rows (dark ones included) see the type.
        MoreFaunaRows.bind("sturgeon",STURGEON);
    }
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(STURGEON,Sturgeon.createAttributes());
    }
    /** The sturgeon has no biome list: water animals are put in by the stock's column rules. Nothing is added to any biome. */
    static void registerSpawns() {}

    // ---------------------------------------------------------------- the column rules

    /** {@link #sturgeonWaterColumn} pure: a column whose thermal is over the fresh-water cold limit and at most
     *  {@link SturgeonRules#WARMEST}, unfrozen, with EITHER a big river (the river clause of {@code MobSpawns.warmMuddy}, 3 or more
     *  deep) OR a deep lake (4 or more deep). No sediment clause: a sturgeon takes sand, gravel and mud. */
    public static boolean sturgeonWater(PlanetModel.Sample column,int sea,double thermal) {
        if(thermal<=MobSpawns.FRESH_COLDEST||thermal>SturgeonRules.WARMEST||column.temperature()<=Freezing.MOVING_WATER) return false;
        boolean river=column.channelDistance()<MobSpawns.CRAYFISH_CHANNEL&&Double.isFinite(column.riverWater())&&column.riverWater()>sea+1
                &&column.riverWater()-column.height()>=SturgeonRules.RIVER_DEPTH;
        boolean lake=Double.isFinite(column.water())&&column.water()>sea+.01&&column.water()-column.height()>=SturgeonRules.LAKE_DEPTH;
        return river||lake;
    }
    public static boolean sturgeonWaterColumn(PlanetModel planet,int blockX,int blockZ) {
        var column=planet.column(blockX,blockZ);
        return sturgeonWater(column,planet.config.seaLevel(),MobSpawns.thermal(planet,blockX,blockZ))
                &&!SodaLakes.of(planet).water(column,blockX,blockZ);
    }
    /** {@link #sturgeonRunColumn} pure: the water rule AND the salmon model runs this reach AND the progress is 0 to .6. */
    public static boolean sturgeonRun(boolean water,boolean reaches,double progress) {
        return water&&reaches&&progress>=0&&progress<=SturgeonRules.RUN_PROGRESS_MAX;
    }
    /** The lower and middle river of a run: where sturgeon spawn (the headwater gravel stays the salmon's). */
    public static boolean sturgeonRunColumn(PlanetModel planet,int blockX,int blockZ) {
        if(!sturgeonWaterColumn(planet,blockX,blockZ)) return false;
        var runs=SalmonRuns.of(planet);
        return sturgeonRun(true,runs.reachesBlock(blockX,blockZ),runs.progressAt(blockX,blockZ));
    }
}
