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

/** SMALL FAUNA 2.12 / 2.0.6 (SF-12). The eel's entity type, its spawn egg, its two foods and its bucket, and the lines that put it
 *  in the game: the registry, the river's push on it, the otter's meal and the stock's row. {@code SmallFaunaContent}'s eel slot
 *  calls {@link #register()} and {@link #registerAttributes()}, one line each.
 *
 *  The type is MISC (was WATER_AMBIENT: ABUNDANCE 2.5), which vanilla's spawner never rolls for it (no biome lists it; the stock does): the category only
 *  sets despawn, and the stock marks what it puts down as not persistent. */
public final class EelContent {
    private EelContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** .9 by .2 (design 2.1): 22 texels, 1.7 cods long. */
    public static final EntityType<Eel> EEL=EntityType.Builder.of(Eel::new,MobCategory.MISC)
            .sized(EelRules.WIDTH,EelRules.HEIGHT).eyeHeight(.1F).clientTrackingRange(4)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("eel")));
    public static final Item EEL_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("eel_spawn_egg"))).spawns(EEL).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    /** Food (2.0.6): raw 2 and .1, cooked 6 and .7. */
    public static final Item RAW_EEL=new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("raw_eel")))
            .food(FoodRules.plain(2, .1F)));
    public static final Item COOKED_EEL=new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("cooked_eel")))
            .food(FoodRules.plain(6, .7F)));
    /** Vanilla's own mob bucket: the eel comes back as it left, and a bucketed one stays (it is the player's). */
    public static final Item BUCKET_OF_EEL=new MobBucketItem(EEL,Fluids.WATER,SoundEvents.BUCKET_EMPTY_FISH,
            new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("bucket_of_eel"))).stacksTo(1));

    /** Ticks an otter takes to eat one in its jaws: a cod is 80, a salmon 140; an eel (long, worth .40) a good meal. */
    public static final int OTTER_EAT_TICKS=110;

    /** Called from the eel slot of {@code SmallFaunaContent.register()}. */
    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("eel"),EEL);
        Registry.register(BuiltInRegistries.ITEM,id("eel_spawn_egg"),EEL_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("raw_eel"),RAW_EEL);
        Registry.register(BuiltInRegistries.ITEM,id("cooked_eel"),COOKED_EEL);
        Registry.register(BuiltInRegistries.ITEM,id("bucket_of_eel"),BUCKET_OF_EEL);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries->entries.accept(BUCKET_OF_EEL));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(entries->{
            entries.accept(RAW_EEL);entries.accept(COOKED_EEL);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(EEL_SPAWN_EGG));
        // An egg or a bucket puts it in any water; the stock has its own rules (the table row).
        SpawnPlacements.register(EEL,SpawnPlacementTypes.IN_WATER,Heightmap.Types.OCEAN_FLOOR,Eel::checkSpawnRules);
        // A bed animal: the river moves it at the crayfish's coupling, a fifth of the open-water fish's .35.
        RiverEntityCurrent.registerCoupling(entity->entity instanceof Eel?EelRules.COUPLING:Double.NaN);

        OtterPrey.registerRaw(FoodWeb.EEL,RAW_EEL,OTTER_EAT_TICKS);
        // The stock puts it down (a row with no animal bound is skipped).
        SmallFaunaStock.bind("eel",EEL);
    }
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(EEL,Eel.createAttributes());
    }
}
