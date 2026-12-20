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
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.RiverEntityCurrent;
import org.realisticworldgen.fabric.mob.OtterPrey;

/** SMALL FAUNA 2.6 / 2.0.6 (SF-6). The brook trout's entity type, its spawn egg, its two foods and its bucket, and the lines that
 *  put it in the game: the registry, the river's push on it, the otter's meal and the stock's row. {@code SmallFaunaContent}'s
 *  brook-trout slot calls {@link #register()} and {@link #registerAttributes()}, one line each.
 *
 *  The type is MISC (was WATER_AMBIENT: ABUNDANCE 2.5), which vanilla's spawner never rolls for it (no biome lists it; the stock does): the category only
 *  sets despawn, and the stock marks what it puts down as not persistent. */
public final class BrookTroutContent {
    private BrookTroutContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** .55 by .35 (design 2.1): a little bigger than a cod. */
    public static final EntityType<BrookTrout> BROOK_TROUT=EntityType.Builder.of(BrookTrout::new,MobCategory.MISC)
            .sized(BrookTrout.WIDTH,BrookTrout.HEIGHT).eyeHeight(.2F).clientTrackingRange(4)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("brook_trout")));
    public static final Item BROOK_TROUT_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("brook_trout_spawn_egg"))).spawns(BROOK_TROUT).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    /** Food (2.0.6): raw 2 and .1 (a cod), cooked 6 and .8 (better than a cooked cod's 5 and .6: a trout is the table fish). */
    public static final Item RAW_BROOK_TROUT=new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("raw_brook_trout")))
            .food(FoodRules.plain(2, .1F)));
    public static final Item COOKED_BROOK_TROUT=new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("cooked_brook_trout")))
            .food(FoodRules.plain(6, .8F)));
    /** Vanilla's own mob bucket: the fish comes back as it left, and a bucketed one stays (it is the player's). */
    public static final Item BUCKET_OF_BROOK_TROUT=new MobBucketItem(BROOK_TROUT,Fluids.WATER,SoundEvents.BUCKET_EMPTY_FISH,
            new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("bucket_of_brook_trout"))).stacksTo(1));

    /** Ticks an otter takes to eat one in its jaws: a cod is 80, a trout a little more. */
    public static final int OTTER_EAT_TICKS=90;

    /** Called from the brook-trout slot of {@code SmallFaunaContent.register()}. */
    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("brook_trout"),BROOK_TROUT);
        Registry.register(BuiltInRegistries.ITEM,id("brook_trout_spawn_egg"),BROOK_TROUT_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("raw_brook_trout"),RAW_BROOK_TROUT);
        Registry.register(BuiltInRegistries.ITEM,id("cooked_brook_trout"),COOKED_BROOK_TROUT);
        Registry.register(BuiltInRegistries.ITEM,id("bucket_of_brook_trout"),BUCKET_OF_BROOK_TROUT);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries->entries.accept(BUCKET_OF_BROOK_TROUT));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(entries->{
            entries.accept(RAW_BROOK_TROUT);entries.accept(COOKED_BROOK_TROUT);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(BROOK_TROUT_SPAWN_EGG));
        // An egg or a bucket puts it in any water; the stock has its own rules (the table row).
        SpawnPlacements.register(BROOK_TROUT,SpawnPlacementTypes.IN_WATER,Heightmap.Types.OCEAN_FLOOR,BrookTrout::checkSpawnRules);
        // The river moves it at the fish coupling of the tagged swimmers; nothing else does.
        RiverEntityCurrent.registerCoupling(entity->entity instanceof BrookTrout?BrookTroutRules.COUPLING:Double.NaN);

        OtterPrey.registerRaw(FoodWeb.BROOK_TROUT,RAW_BROOK_TROUT,OTTER_EAT_TICKS);
        // The stock puts it down (a row with no animal bound is skipped).
        SmallFaunaStock.bind("brook_trout",BROOK_TROUT);
    }
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(BROOK_TROUT,BrookTrout.createAttributes());
    }
}
