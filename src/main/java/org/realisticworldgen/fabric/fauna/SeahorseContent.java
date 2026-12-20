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
import org.realisticworldgen.fabric.RealisticWorldgen;

/** SMALL FAUNA 2.21 (SF2-27). The seahorse's entity type, spawn egg, bucket and registration, called from the {@code seahorse} slot of
 *  {@link FaunaTwoContent} (which stays free of static game state so a test can load it without a bootstrapped game). */
public final class SeahorseContent {
    private SeahorseContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** 2.1: a hitbox of .3 by .85 (the picked look D, 13 texels tall; SF2-56), MISC like every stocked animal (ABUNDANCE), tracked 8 chunks. */
    public static final EntityType<Seahorse> SEAHORSE=EntityType.Builder.of(Seahorse::new,MobCategory.MISC)
            .sized(.3F,.85F).eyeHeight(.7F).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("seahorse")));
    public static final Item SEAHORSE_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("seahorse_spawn_egg"))).spawns(SEAHORSE).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    /** Vanilla's mob bucket: the seahorse comes back as it left (colour and sex kept) and stays, a bucketed animal being persistent.
     *  No raw or cooked item: it drops the bucket only (2.21). */
    public static final Item BUCKET_OF_SEAHORSE=new MobBucketItem(SEAHORSE,Fluids.WATER,SoundEvents.BUCKET_EMPTY_FISH,
            new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("bucket_of_seahorse"))).stacksTo(1));

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("seahorse"),SEAHORSE);
        Registry.register(BuiltInRegistries.ITEM,id("seahorse_spawn_egg"),SEAHORSE_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("bucket_of_seahorse"),BUCKET_OF_SEAHORSE);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(SEAHORSE_SPAWN_EGG));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries->entries.accept(BUCKET_OF_SEAHORSE));
        SpawnPlacements.register(SEAHORSE,SpawnPlacementTypes.IN_WATER,Heightmap.Types.OCEAN_FLOOR,Seahorse::checkSpawnRules);
        SmallFaunaStock.bind("seahorse",SEAHORSE);
    }
    static void registerAttributes() {FabricDefaultAttributeRegistry.register(SEAHORSE,Seahorse.createAttributes());}
}
