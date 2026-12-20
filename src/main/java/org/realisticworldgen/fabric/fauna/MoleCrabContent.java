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

/** SMALL FAUNA 2.19 (SF2-25). The mole crab's entity type, its spawn egg, the {@code mole_crab} bait item and the registration, called
 *  from the {@code mole_crab} slot of {@link FaunaTwoContent} (which stays free of static game state so a test can load it without a
 *  bootstrapped game). */
public final class MoleCrabContent {
    private MoleCrabContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** 2.1: a flat picture with a thin pick box (.4 by .1, a little taller than the earthworm's so a buried crab can be clicked),
     *  MISC (a sprite is no mob and counts against no vanilla cap), tracked 32 blocks, updated every 100 ticks, never saved or summoned. */
    public static final EntityType<MoleCrab> MOLE_CRAB=EntityType.Builder.<MoleCrab>of(MoleCrab::new,MobCategory.MISC)
            .sized(.4F,.1F).clientTrackingRange(2).updateInterval(100).noSave().noSummon()
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("mole_crab")));
    public static final Item MOLE_CRAB_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("mole_crab_spawn_egg"))).spawns(MOLE_CRAB).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    /** 2.0.5: picked off the sand by hand; bait in {@code #realistic_worldgen:fishing_bait}; not food. */
    public static final Item MOLE_CRAB_ITEM=new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("mole_crab"))));

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("mole_crab"),MOLE_CRAB);
        Registry.register(BuiltInRegistries.ITEM,id("mole_crab_spawn_egg"),MOLE_CRAB_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("mole_crab"),MOLE_CRAB_ITEM);
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS)
                .register(entries->entries.accept(MOLE_CRAB_SPAWN_EGG));
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS)
                .register(entries->entries.accept(MOLE_CRAB_ITEM));
        // The stock puts the beds down on the swash (its row, FaunaTwoRows); a spawn egg may put one anywhere and it leaves at its
        // first check if the sand under it is dry. A flat sprite is no Mob, so it has no spawn placement and no attributes.
        SmallFaunaStock.bind("mole_crab",MOLE_CRAB);
    }
    static void registerAttributes() {}
}
