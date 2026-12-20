package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** SMALL FAUNA 2.7 (SF2-13). The two snail types and their spawn eggs. Both are {@link Crawler} types (MISC, never saved or
 *  summoned, tracked to 32 blocks, updated every 20 ticks), sized as the design's table says: the garden snail .25 by .2, the pond
 *  snail .2 by .2. The snails drop nothing and have no item but the egg. Called from the two snail slots of
 *  {@link FaunaTwoContent}. */
public final class SnailContent {
    private SnailContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    public static final EntityType<GardenSnail> GARDEN_SNAIL=Crawler.<GardenSnail>typeBuilder(GardenSnail::new,.25F,.2F)
            .build(Crawler.typeKey("garden_snail"));
    public static final EntityType<PondSnail> POND_SNAIL=Crawler.<PondSnail>typeBuilder(PondSnail::new,.2F,.2F)
            .build(Crawler.typeKey("pond_snail"));

    public static final Item GARDEN_SNAIL_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("garden_snail_spawn_egg"))).spawns(GARDEN_SNAIL).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    public static final Item POND_SNAIL_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("pond_snail_spawn_egg"))).spawns(POND_SNAIL).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** The garden snail slot of {@code FaunaTwoContent.register()}. */
    static void registerGarden() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("garden_snail"),GARDEN_SNAIL);
        Registry.register(BuiltInRegistries.ITEM,id("garden_snail_spawn_egg"),GARDEN_SNAIL_SPAWN_EGG);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(GARDEN_SNAIL_SPAWN_EGG));
        SmallFaunaStock.bind("garden_snail",GARDEN_SNAIL);
    }
    /** The pond snail slot of {@code FaunaTwoContent.register()}. */
    static void registerPond() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("pond_snail"),POND_SNAIL);
        Registry.register(BuiltInRegistries.ITEM,id("pond_snail_spawn_egg"),POND_SNAIL_SPAWN_EGG);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(POND_SNAIL_SPAWN_EGG));
        SmallFaunaStock.bind("pond_snail",POND_SNAIL);
    }
}
