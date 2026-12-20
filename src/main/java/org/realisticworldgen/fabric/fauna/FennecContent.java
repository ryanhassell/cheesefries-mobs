package org.realisticworldgen.fabric.fauna;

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

/** SMALL FAUNA 2.28 (SF2-34). The fennec's entity type, spawn egg and registration, called from the {@code fennec} slot of
 *  {@link FaunaTwoContent} (which stays free of static game state so a test can load it without a bootstrapped game). */
public final class FennecContent {
    private FennecContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** 2.1: a hitbox of .45 by .5 (.7 of a fox). MISC like every stocked animal (ABUNDANCE): the stock puts it down, never vanilla's spawner. */
    public static final EntityType<Fennec> FENNEC=EntityType.Builder.of(Fennec::new,MobCategory.MISC)
            .sized(.45F,.5F).eyeHeight(.35F).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("fennec")));
    /** 2.0.5: no item, no bucket; a spawn egg only. */
    public static final Item FENNEC_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("fennec_spawn_egg"))).spawns(FENNEC).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("fennec"),FENNEC);
        Registry.register(BuiltInRegistries.ITEM,id("fennec_spawn_egg"),FENNEC_SPAWN_EGG);
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS)
                .register(entries->entries.accept(FENNEC_SPAWN_EGG));
        // Put down by the stock on dune sand; an egg or a command may put it anywhere.
        SpawnPlacements.register(FENNEC,SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,Fennec::checkSpawnRules);
        SmallFaunaStock.bind("fennec",FENNEC);
    }
    static void registerAttributes() {
        net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry.register(FENNEC,Fennec.createAttributes());
    }
}
