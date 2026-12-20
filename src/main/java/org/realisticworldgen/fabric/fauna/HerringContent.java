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
import org.realisticworldgen.fabric.mob.OtterPrey;

/** SMALL FAUNA 2.10 / 2.0.6 (SF-10). The herring's entity type, its spawn egg, its two foods and its bucket, and the lines that
 *  put it in the game: the registry, the otter's jaws and the stock's row. {@code SmallFaunaContent}'s herring slot calls
 *  {@link #register()} and {@link #registerAttributes()}, one line each.
 *
 *  The type is MISC (was WATER_AMBIENT: ABUNDANCE 2.5), which vanilla's spawner never rolls for it (no biome lists it; the stock and the bait balls put it
 *  in the sea): the category only sets despawn. It lives in the sea, so it has no river coupling. */
public final class HerringContent {
    private HerringContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** .4 by .25 (design 2.1): three quarters of a cod. */
    public static final EntityType<Herring> HERRING=EntityType.Builder.of(Herring::new,MobCategory.MISC)
            .sized(Herring.WIDTH,Herring.HEIGHT).eyeHeight(.12F).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("herring")));
    public static final Item HERRING_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("herring_spawn_egg"))).spawns(HERRING).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    /** Food (2.0.6): raw 2 and .1, cooked 5 and .6 (a cod's numbers). */
    public static final Item RAW_HERRING=new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("raw_herring")))
            .food(FoodRules.plain(2, .1F)));
    public static final Item COOKED_HERRING=new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("cooked_herring")))
            .food(FoodRules.plain(5, .6F)));
    /** Vanilla's own mob bucket: the fish comes back as it left, and a bucketed one stays (it is the player's). */
    public static final Item BUCKET_OF_HERRING=new MobBucketItem(HERRING,Fluids.WATER,SoundEvents.BUCKET_EMPTY_FISH,
            new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("bucket_of_herring"))).stacksTo(1));

    /** Ticks an otter takes to eat one in its jaws (a cod is 80; a herring is a small mouthful). */
    public static final int OTTER_EAT_TICKS=50;

    /** Called from the herring slot of {@code SmallFaunaContent.register()}. */
    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("herring"),HERRING);
        Registry.register(BuiltInRegistries.ITEM,id("herring_spawn_egg"),HERRING_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("raw_herring"),RAW_HERRING);
        Registry.register(BuiltInRegistries.ITEM,id("cooked_herring"),COOKED_HERRING);
        Registry.register(BuiltInRegistries.ITEM,id("bucket_of_herring"),BUCKET_OF_HERRING);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries->entries.accept(BUCKET_OF_HERRING));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(entries->{
            entries.accept(RAW_HERRING);entries.accept(COOKED_HERRING);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(HERRING_SPAWN_EGG));
        // An egg or a bucket puts it in any water; the stock has its own rules (the table row).
        SpawnPlacements.register(HERRING,SpawnPlacementTypes.IN_WATER,Heightmap.Types.OCEAN_FLOOR,Herring::checkSpawnRules);

        OtterPrey.registerRaw(FoodWeb.HERRING,RAW_HERRING,OTTER_EAT_TICKS);
        // The stock puts a free shoal down (a row with no animal bound is skipped).
        SmallFaunaStock.bind("herring",HERRING);
    }
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(HERRING,Herring.createAttributes());
    }
}
