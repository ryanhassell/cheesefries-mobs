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

/** SMALL FAUNA 2.22 (SF2-28). The sea slug type and its spawn egg. A {@link Crawler} type (MISC, never saved or summoned, tracked
 *  to 32 blocks, updated every 20 ticks), .25 wide by .1 high as the design's size table says. It drops nothing and has no item but
 *  the egg. Called from the sea slug slot of {@link FaunaTwoContent}. */
public final class SeaSlugContent {
    private SeaSlugContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    public static final EntityType<SeaSlug> SEA_SLUG=Crawler.<SeaSlug>typeBuilder(SeaSlug::new,.25F,.1F).build(Crawler.typeKey("sea_slug"));

    public static final Item SEA_SLUG_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("sea_slug_spawn_egg"))).spawns(SEA_SLUG).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** The sea slug slot of {@code FaunaTwoContent.register()}. */
    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("sea_slug"),SEA_SLUG);
        Registry.register(BuiltInRegistries.ITEM,id("sea_slug_spawn_egg"),SEA_SLUG_SPAWN_EGG);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(SEA_SLUG_SPAWN_EGG));
        SmallFaunaStock.bind("sea_slug",SEA_SLUG);
    }
}
