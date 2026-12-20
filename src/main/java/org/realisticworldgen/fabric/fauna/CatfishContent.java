package org.realisticworldgen.fabric.fauna;

import org.realisticworldgen.fabric.FoodRules;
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
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.RiverEntityCurrent;
import org.realisticworldgen.fabric.mob.OtterPrey;

/** SMALL FAUNA 2.9 / 2.0.6 (SF-9). The catfish's entity type, its spawn egg, its two foods and its bucket, and the lines that
 *  put it in the game: the registry, the river's push on it, the otter's meal and the stock's row. {@code SmallFaunaContent}'s
 *  catfish slot calls {@link #register()} and {@link #registerAttributes()}, one line each.
 *
 *  The type is MISC (was WATER_AMBIENT: ABUNDANCE 2.5), which vanilla's spawner never rolls for it (no biome lists it; the stock does): the category only
 *  sets despawn, and the stock marks what it puts down as not persistent. */
public final class CatfishContent {
    private CatfishContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** .8 by .4 at scale 1 (design 2.1): 1.4 cods long; the SCALE attribute grows it (a giant is 2.0 to 2.6). */
    public static final EntityType<Catfish> CATFISH=EntityType.Builder.of(Catfish::new,MobCategory.MISC)
            .sized(CatfishRules.WIDTH,CatfishRules.HEIGHT).eyeHeight(.2F).clientTrackingRange(4)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("catfish")));
    public static final Item CATFISH_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("catfish_spawn_egg"))).spawns(CATFISH).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    /** Food (2.0.6): raw 2 and .2, cooked 6 and .7 (design 2.0.6). */
    public static final Item RAW_CATFISH=new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("raw_catfish")))
            .food(FoodRules.plain(2, .2F)));
    public static final Item COOKED_CATFISH=new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("cooked_catfish")))
            .food(FoodRules.plain(6, .7F)));
    /** Vanilla's own mob bucket: the fish comes back as it left, and a bucketed one stays (it is the player's). */
    public static final Item BUCKET_OF_CATFISH=new MobBucketItem(CATFISH,Fluids.WATER,SoundEvents.BUCKET_EMPTY_FISH,
            new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("bucket_of_catfish"))).stacksTo(1));

    /** Ticks an otter takes to eat one in its jaws: a cod is 80, a catfish (the biggest it will take) a good deal more. */
    public static final int OTTER_EAT_TICKS=110;
    /** A giant's own loot table: 3 to 5 raw catfish (design 2.0.6). */
    public static final ResourceKey<LootTable> GIANT_LOOT=ResourceKey.create(Registries.LOOT_TABLE,id("entities/catfish_giant"));

    /** Called from the catfish slot of {@code SmallFaunaContent.register()}. */
    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("catfish"),CATFISH);
        Registry.register(BuiltInRegistries.ITEM,id("catfish_spawn_egg"),CATFISH_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("raw_catfish"),RAW_CATFISH);
        Registry.register(BuiltInRegistries.ITEM,id("cooked_catfish"),COOKED_CATFISH);
        Registry.register(BuiltInRegistries.ITEM,id("bucket_of_catfish"),BUCKET_OF_CATFISH);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries->entries.accept(BUCKET_OF_CATFISH));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(entries->{
            entries.accept(RAW_CATFISH);entries.accept(COOKED_CATFISH);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(CATFISH_SPAWN_EGG));
        // An egg or a bucket puts it in any water; the stock has its own rules (the table row).
        SpawnPlacements.register(CATFISH,SpawnPlacementTypes.IN_WATER,Heightmap.Types.OCEAN_FLOOR,Catfish::checkSpawnRules);
        // A bed animal: the river moves it at the crayfish's coupling, a fifth of the open-water fish's .35.
        RiverEntityCurrent.registerCoupling(entity->entity instanceof Catfish?CatfishRules.COUPLING:Double.NaN);

        OtterPrey.registerRaw(FoodWeb.CATFISH,RAW_CATFISH,OTTER_EAT_TICKS);
        // The stock puts it down (a row with no animal bound is skipped).
        SmallFaunaStock.bind("catfish",CATFISH);
    }
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(CATFISH,Catfish.createAttributes());
    }
}
