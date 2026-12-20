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

/** SMALL FAUNA 2.24 (SF2-30). The yeti crab cluster's entity type, spawn egg and registration, called from the {@code yeti_crab_cluster} slot of
 *  {@link FaunaTwoContent} (which stays free of static game state so a test can load it without a bootstrapped game). */
public final class YetiCrabContent {
    private YetiCrabContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    public static final EntityType<YetiCrabCluster> YETI_CRAB_CLUSTER=EntityType.Builder.of(YetiCrabCluster::new,MobCategory.MISC)
            .sized(YetiCrabCluster.WIDTH,YetiCrabCluster.HEIGHT).eyeHeight(YetiCrabCluster.HEIGHT/2).clientTrackingRange(4)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("yeti_crab_cluster")));
    public static final Item YETI_CRAB_CLUSTER_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("yeti_crab_cluster_spawn_egg"))).spawns(YETI_CRAB_CLUSTER).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("yeti_crab_cluster"),YETI_CRAB_CLUSTER);
        Registry.register(BuiltInRegistries.ITEM,id("yeti_crab_cluster_spawn_egg"),YETI_CRAB_CLUSTER_SPAWN_EGG);
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS)
                .register(entries->entries.accept(YETI_CRAB_CLUSTER_SPAWN_EGG));
        // Placed on a smoker's chimney wall by the stock; a spawn egg or a command needs the same wall. No bucket, no drops (2.0.5).
        SpawnPlacements.register(YETI_CRAB_CLUSTER,SpawnPlacementTypes.IN_WATER,Heightmap.Types.OCEAN_FLOOR,YetiCrabCluster::checkSpawnRules);
        SmallFaunaStock.bind("yeti_crab_cluster",YETI_CRAB_CLUSTER);
    }
    static void registerAttributes() {
        net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry.register(YETI_CRAB_CLUSTER,YetiCrabCluster.createAttributes());
    }
}
