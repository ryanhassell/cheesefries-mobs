package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** SMALL FAUNA 2.20 (SF2-26). The starfish's entity type, spawn egg and registration, called from the {@code starfish} slot of
 *  {@link FaunaTwoContent} (which stays free of static game state so a test can load it without a bootstrapped game). */
public final class StarfishContent {
    private StarfishContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** 2.1: a picture .6 across with a thin pick box, MISC like every stocked animal (ABUNDANCE), tracked 32 blocks, updated every
     *  100 ticks (it never moves), never saved. Summonable so a spawn egg or a command can place one (it settles on the way in). */
    public static final EntityType<Starfish> STARFISH=EntityType.Builder.<Starfish>of(Starfish::new,MobCategory.MISC)
            .sized(Starfish.SIZE,.05F).clientTrackingRange(2).updateInterval(100).noSave()
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("starfish")));
    public static final Item STARFISH_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("starfish_spawn_egg"))).spawns(STARFISH).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("starfish"),STARFISH);
        Registry.register(BuiltInRegistries.ITEM,id("starfish_spawn_egg"),STARFISH_SPAWN_EGG);
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS)
                .register(entries->entries.accept(STARFISH_SPAWN_EGG));
        // Put down on the bed by the stock; no bucket, no drops, no item (2.0.5): a starfish in a bucket does not make sense here.
        SmallFaunaStock.bind("starfish",STARFISH);
    }
    static void registerAttributes() {}
}
