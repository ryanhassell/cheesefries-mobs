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

/** SMALL FAUNA 2.18 (SF2-24). The ice worm's entity type, spawn egg and registration, called from the {@code ice_worm} slot of
 *  {@link FaunaTwoContent} (which stays free of static game state so a test can load it without a bootstrapped game). */
public final class IceWormContent {
    private IceWormContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** 2.1: a flat picture with a thin pick box (.4 by .1: the worm itself is a thread, the box is a little larger so it can be
     *  clicked), MISC (a sprite is no mob and counts against no vanilla cap), tracked 32 blocks, updated every 100 ticks (it never
     *  moves), never saved. Summonable so a spawn egg or a command can place one. */
    public static final EntityType<IceWorm> ICE_WORM=EntityType.Builder.<IceWorm>of(IceWorm::new,MobCategory.MISC)
            .sized(.4F,.1F).clientTrackingRange(2).updateInterval(100).noSave()
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("ice_worm")));
    public static final Item ICE_WORM_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("ice_worm_spawn_egg"))).spawns(ICE_WORM).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("ice_worm"),ICE_WORM);
        Registry.register(BuiltInRegistries.ITEM,id("ice_worm_spawn_egg"),ICE_WORM_SPAWN_EGG);
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS)
                .register(entries->entries.accept(ICE_WORM_SPAWN_EGG));
        // Put down on glacier and ice shelf tops by the stock; no bucket, no drops, no item (2.0.5). A flat sprite is no Mob, so it
        // has no spawn placement and no attributes.
        SmallFaunaStock.bind("ice_worm",ICE_WORM);
    }
    static void registerAttributes() {}
}
