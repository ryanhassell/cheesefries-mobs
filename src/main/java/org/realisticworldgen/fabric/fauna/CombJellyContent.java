package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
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
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** SMALL FAUNA 2.25 (SF2-31). The comb jelly's entity type, spawn egg and registration, called from the {@code comb_jelly} slot of
 *  {@link FaunaTwoContent} (which stays free of static game state so a test can load it without a bootstrapped game). No bucket and no
 *  food: it drops nothing (2.0.5). */
public final class CombJellyContent {
    private CombJellyContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** 2.1: a hitbox of .35 by .6 (the installed look's own box: its pivot floats 2.3 units clear of the floor; the design's .45 was the stand-in's), MISC like every stocked animal (ABUNDANCE), tracked 8 chunks. */
    public static final EntityType<CombJelly> COMB_JELLY=EntityType.Builder.of(CombJelly::new,MobCategory.MISC)
            .sized(.35F,(float)CombJellyRules.HEIGHT).eyeHeight(.3F).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("comb_jelly")));
    public static final Item COMB_JELLY_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("comb_jelly_spawn_egg"))).spawns(COMB_JELLY).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("comb_jelly"),COMB_JELLY);
        Registry.register(BuiltInRegistries.ITEM,id("comb_jelly_spawn_egg"),COMB_JELLY_SPAWN_EGG);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(COMB_JELLY_SPAWN_EGG));
        SpawnPlacements.register(COMB_JELLY,SpawnPlacementTypes.IN_WATER,Heightmap.Types.OCEAN_FLOOR,CombJelly::checkSpawnRules);
        SmallFaunaStock.bind("comb_jelly",COMB_JELLY);
    }
    static void registerAttributes() {FabricDefaultAttributeRegistry.register(COMB_JELLY,CombJelly.createAttributes());}
}
