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

/** SMALL FAUNA 2.16 (SF2-22). The krill swarm's entity type, spawn egg and registration, called from the {@code krill_swarm} slot of
 *  {@link FaunaTwoContent} (which stays free of static game state so a test can load it without a bootstrapped game). */
public final class KrillContent {
    private KrillContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** 2.1 and 2.16: ONE hitbox of 2.0 by 1.0 for a whole cloud of 30 to 60 krill; MISC like every stocked animal (ABUNDANCE); the client
     *  draws the members, so it is tracked 4 chunks out (the draw is culled at {@link SmallFaunaBudget#SWARM_DRAW} blocks anyway). */
    public static final EntityType<KrillSwarm> KRILL_SWARM=EntityType.Builder.of(KrillSwarm::new,MobCategory.MISC)
            .sized(KrillSwarm.WIDTH,KrillSwarm.HEIGHT).eyeHeight(KrillSwarm.HEIGHT/2).clientTrackingRange(4)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("krill_swarm")));
    public static final Item KRILL_SWARM_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("krill_swarm_spawn_egg"))).spawns(KRILL_SWARM).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("krill_swarm"),KRILL_SWARM);
        Registry.register(BuiltInRegistries.ITEM,id("krill_swarm_spawn_egg"),KRILL_SWARM_SPAWN_EGG);
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS)
                .register(entries->entries.accept(KRILL_SWARM_SPAWN_EGG));
        // Placed in water by the stock; a spawn egg or a command may put it in any. No bucket, no drops (2.0.5).
        SpawnPlacements.register(KRILL_SWARM,SpawnPlacementTypes.IN_WATER,Heightmap.Types.OCEAN_FLOOR,KrillSwarm::checkSpawnRules);
        SmallFaunaStock.bind("krill_swarm",KRILL_SWARM);
    }
    static void registerAttributes() {
        net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry.register(KRILL_SWARM,KrillSwarm.createAttributes());
    }
}
