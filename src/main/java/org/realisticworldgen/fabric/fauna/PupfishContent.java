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

/** SMALL FAUNA 2.27 (SF2-33). The desert pupfish's entity type, spawn egg, bucket and registration, called from the {@code pupfish} slot of
 *  {@link FaunaTwoContent} (which stays free of static game state so a test can load it without a bootstrapped game). */
public final class PupfishContent {
    private PupfishContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** 2.1: a hitbox of .25 by .15 (5 texels, .35 of a cod), MISC like every stocked animal (ABUNDANCE), tracked 4 chunks like the other
     *  bed fish. */
    public static final EntityType<Pupfish> PUPFISH=EntityType.Builder.of(Pupfish::new,MobCategory.MISC)
            .sized(PupfishRules.WIDTH,PupfishRules.HEIGHT).eyeHeight(.08F).clientTrackingRange(4)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("pupfish")));
    public static final Item PUPFISH_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("pupfish_spawn_egg"))).spawns(PUPFISH).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    /** Vanilla's mob bucket: the pupfish comes back as it left (sex kept) and stays, a bucketed animal being persistent.
     *  No raw or cooked item: it drops the bucket only (2.27, 2.0.5). */
    public static final Item BUCKET_OF_PUPFISH=new MobBucketItem(PUPFISH,Fluids.WATER,SoundEvents.BUCKET_EMPTY_FISH,
            new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("bucket_of_pupfish"))).stacksTo(1));

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("pupfish"),PUPFISH);
        Registry.register(BuiltInRegistries.ITEM,id("pupfish_spawn_egg"),PUPFISH_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("bucket_of_pupfish"),BUCKET_OF_PUPFISH);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(PUPFISH_SPAWN_EGG));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries->entries.accept(BUCKET_OF_PUPFISH));
        SpawnPlacements.register(PUPFISH,SpawnPlacementTypes.IN_WATER,Heightmap.Types.OCEAN_FLOOR,Pupfish::checkSpawnRules);
        SmallFaunaStock.bind("pupfish",PUPFISH);
    }
    static void registerAttributes() {FabricDefaultAttributeRegistry.register(PUPFISH,Pupfish.createAttributes());}
}
