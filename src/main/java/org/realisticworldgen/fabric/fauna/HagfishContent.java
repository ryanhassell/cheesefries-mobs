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
import net.minecraft.world.level.storage.loot.LootTable;
import org.realisticworldgen.fabric.FoodRules;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.PlanetModel;
import org.realisticworldgen.planet.Sediment;
import org.realisticworldgen.planet.WhaleFalls;

/** MORE FAUNA MF-B14 (hagfish.md 4 and 7). The hagfish's entity type, its spawn egg, its raw and cooked food and its bucket (the
 *  three items have their own models), its two loot tables, and where it lives: the soft cold floor of the
 *  deep sea, stocked near a player by {@link MoreFaunaRows}' hagfish row (no {@code addSpawn}: a small animal is never in a biome list).
 *  {@link MoreFaunaContent} calls {@link #register()} and {@link #registerAttributes()} from its hagfish slots.
 *
 *  <h2>The column rule</h2>
 *  {@link #deepMud}: the floor at least {@link #DEEP} under the sea, and either cold (thermal at most the herring's temperate edge)
 *  or deep enough that the sea is cold under any sky ({@link WhaleFalls#FALL_DEEP}), over a soft bed (silt, clay, organic muck or
 *  abyssal ooze); or, on any floor that deep, a whale fall within {@link #FALL_NEAR} or the giant isopod's floor. Never in a brine
 *  pool's brine. */
public final class HagfishContent {
    private HagfishContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** .3 by .2: the minnow's box, the smallest the mod's fish are clicked in (Z3's .2 floor). */
    public static final float WIDTH=.3F,HEIGHT=.2F;
    public static final EntityType<Hagfish> HAGFISH=EntityType.Builder.of(Hagfish::new,MobCategory.MISC)
            .sized(WIDTH,HEIGHT).eyeHeight(.1F).clientTrackingRange(4)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("hagfish")));
    public static final Item HAGFISH_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("hagfish_spawn_egg"))).spawns(HAGFISH).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    /** Food as the herring's: raw 2 and .1, cooked 5 and .6. */
    public static final Item RAW_HAGFISH=new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("raw_hagfish")))
            .food(FoodRules.plain(2, .1F)));
    public static final Item COOKED_HAGFISH=new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("cooked_hagfish")))
            .food(FoodRules.plain(5, .6F)));
    /** Vanilla's own mob bucket, the eel's way. */
    public static final Item BUCKET_OF_HAGFISH=new MobBucketItem(HAGFISH,Fluids.WATER,SoundEvents.BUCKET_EMPTY_FISH,
            new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("bucket_of_hagfish"))).stacksTo(1));
    /** The strike's slimeball (one roll, regrown in 5 minutes by the cooldown) and the death drop. */
    public static final ResourceKey<LootTable> SLIME_LOOT=ResourceKey.create(Registries.LOOT_TABLE,id("gameplay/hagfish_slime"));
    public static final ResourceKey<LootTable> LOOT=ResourceKey.create(Registries.LOOT_TABLE,id("entities/hagfish"));

    // ---------------------------------------------------------------- the column rule

    /** Metres of water over the floor before it is hagfish country (deeper than the reef band, 20; the isopod's is 34). */
    public static final int DEEP=24;
    /** How far a whale fall draws the stock onto any floor (cells only, no block read), and the water over a stocked bed (cells). */
    public static final int FALL_NEAR=48,WATER_OVER=20;

    /** The pure core. {@code column} is the model's column, {@code sea} the sea level, {@code thermal} the column's thermal value,
     *  {@code nearFall} a whale fall within {@link #FALL_NEAR}, {@code isopodFloor} a brine pool's shore or a vent field's floor,
     *  {@code inBrine} the brine itself (it kills a hagfish). */
    public static boolean deepMud(PlanetModel.Sample column,int sea,double thermal,boolean nearFall,boolean isopodFloor,boolean inBrine) {
        if(inBrine) return false;
        double depth=sea-column.height();
        if(depth<DEEP) return false;
        if(nearFall||isopodFloor) return true;
        boolean cold=thermal<=MobSpawns.HERRING_WARMEST||depth>=WhaleFalls.FALL_DEEP;
        var bed=column.sediment();
        return cold&&(MobSpawns.muddyFloor(bed)||bed==Sediment.ABYSSAL);
    }
    /** The rule on the planet model (the stock's domain). The costly reads wait for the depth to pass. */
    public static boolean deepMudColumn(PlanetModel planet,int x,int z) {
        var column=planet.column(x,z);
        int sea=planet.config.seaLevel();
        if(sea-column.height()<DEEP) return false;
        var brine=planet.brinePools().column(x,z);
        boolean inBrine=brine!=null&&brine.brine;
        if(inBrine) return false;
        boolean nearFall=!WhaleFalls.near(planet,x-FALL_NEAR,z-FALL_NEAR,x+FALL_NEAR,z+FALL_NEAR).isEmpty();
        return deepMud(column,sea,MobSpawns.thermal(planet,x,z),nearFall,MobSpawns.isopodFloorColumn(planet,x,z),false);
    }
    /** The block rule: water on a solid bed with {@link #WATER_OVER} cells of water in the column, and a player within 48 (so the stock
     *  never places a fish its far-gone rule would remove at once). */
    public static boolean onDeepMud(ServerLevel level,BlockPos pos) {
        if(!SmallFaunaStock.Rules.water(level,pos)||!level.getBlockState(pos.below()).isSolid()) return false;
        if(SmallFaunaStock.Rules.depth(level,pos,WATER_OVER)<WATER_OVER) return false;
        return level.getNearestPlayer(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5,FALL_NEAR,false)!=null;
    }

    /** Whether the block under it is soft enough for it to dig into: mud (packed too, the abyssal ooze), clay, dirt, sand or gravel. */
    public static boolean soft(net.minecraft.world.level.block.state.BlockState state) {
        return state.is(net.minecraft.world.level.block.Blocks.MUD)||state.is(net.minecraft.world.level.block.Blocks.PACKED_MUD)
                ||state.is(net.minecraft.world.level.block.Blocks.CLAY)||state.is(net.minecraft.world.level.block.Blocks.DIRT)
                ||state.is(net.minecraft.world.level.block.Blocks.COARSE_DIRT)||state.is(net.minecraft.world.level.block.Blocks.SAND)
                ||state.is(net.minecraft.world.level.block.Blocks.RED_SAND)||state.is(net.minecraft.world.level.block.Blocks.GRAVEL);
    }

    // ---------------------------------------------------------------- registration

    /** Called from {@link MoreFaunaContent#register()}. Idempotent: a test that boots the registries and registers again must not hit
     *  the frozen registry. */
    static void register() {
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id("hagfish"))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("hagfish"),HAGFISH);
        Registry.register(BuiltInRegistries.ITEM,id("hagfish_spawn_egg"),HAGFISH_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("raw_hagfish"),RAW_HAGFISH);
        Registry.register(BuiltInRegistries.ITEM,id("cooked_hagfish"),COOKED_HAGFISH);
        Registry.register(BuiltInRegistries.ITEM,id("bucket_of_hagfish"),BUCKET_OF_HAGFISH);
        // Dark until its install card lists it: nothing a player could meet is in a tab before then.
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries->{
            if(MoreFaunaContent.live("hagfish")) entries.accept(BUCKET_OF_HAGFISH);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(entries->{
            if(MoreFaunaContent.live("hagfish")) {entries.accept(RAW_HAGFISH);entries.accept(COOKED_HAGFISH);}
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->{
            if(MoreFaunaContent.live("hagfish")) entries.accept(HAGFISH_SPAWN_EGG);
        });
        // An egg or a bucket puts it in any water; the stock has its own rules (the row).
        SpawnPlacements.register(HAGFISH,SpawnPlacementTypes.IN_WATER,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,Hagfish::checkSpawnRules);
        // The stock puts it down (a dark row is bound all the same).
        MoreFaunaRows.bind("hagfish",HAGFISH);
    }
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(HAGFISH,Hagfish.createAttributes());
    }
}
