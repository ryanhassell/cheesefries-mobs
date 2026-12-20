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

public final class ButterflyContent {
    private ButterflyContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    public static final EntityType<ButterflyCloud> PUDDLING_BUTTERFLIES=EntityType.Builder.<ButterflyCloud>of(ButterflyCloud::new,MobCategory.MISC)
            .sized(1F,.25F).eyeHeight(.12F).clientTrackingRange(4).noSave()
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("puddling_butterflies")));
    public static final Item PUDDLING_BUTTERFLIES_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("puddling_butterflies_spawn_egg"))).spawns(PUDDLING_BUTTERFLIES).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("puddling_butterflies"),PUDDLING_BUTTERFLIES);
        Registry.register(BuiltInRegistries.ITEM,id("puddling_butterflies_spawn_egg"),PUDDLING_BUTTERFLIES_SPAWN_EGG);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(PUDDLING_BUTTERFLIES_SPAWN_EGG));
        SpawnPlacements.register(PUDDLING_BUTTERFLIES,SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,(t,l,r,p,rnd)->true);
        SmallFaunaStock.bind("puddling_butterflies",PUDDLING_BUTTERFLIES);
    }
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(PUDDLING_BUTTERFLIES,ButterflyCloud.createAttributes());
    }
}
