package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** SMALL FAUNA 2.17 (SF2-23). The brine shrimp swarm's entity type, spawn egg, bucket and registration, called from the
 *  {@code brine_shrimp_swarm} slot of {@link FaunaTwoContent} (which stays free of static game state so a test can load it without a
 *  bootstrapped game). */
public final class BrineShrimpContent {
    private BrineShrimpContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** 2.1 and 2.17: ONE hitbox of .8 by .3 for a whole cloud of 6 to 16 shrimp; MISC like every stocked animal (ABUNDANCE); the client draws
     *  the members, so it is tracked 4 chunks out (the draw is culled at {@link SmallFaunaBudget#SWARM_DRAW} blocks anyway). */
    public static final EntityType<BrineShrimpSwarm> BRINE_SHRIMP_SWARM=EntityType.Builder.of(BrineShrimpSwarm::new,MobCategory.MISC)
            .sized(BrineShrimpSwarm.WIDTH,BrineShrimpSwarm.HEIGHT).eyeHeight(BrineShrimpSwarm.HEIGHT/2).clientTrackingRange(4)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("brine_shrimp_swarm")));
    public static final Item BRINE_SHRIMP_SWARM_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("brine_shrimp_swarm_spawn_egg"))).spawns(BRINE_SHRIMP_SWARM).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    /** Vanilla's mob bucket: the swarm comes back as it left, its count kept, and stays (a bucketed animal being persistent). No raw or
     *  cooked item and no drops (2.17: "Drops: bucket only"). */
    public static final Item BUCKET_OF_BRINE_SHRIMP=new MobBucketItem(BRINE_SHRIMP_SWARM,Fluids.WATER,SoundEvents.BUCKET_EMPTY_FISH,
            new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("bucket_of_brine_shrimp"))).stacksTo(1));

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("brine_shrimp_swarm"),BRINE_SHRIMP_SWARM);
        Registry.register(BuiltInRegistries.ITEM,id("brine_shrimp_swarm_spawn_egg"),BRINE_SHRIMP_SWARM_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("bucket_of_brine_shrimp"),BUCKET_OF_BRINE_SHRIMP);
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS)
                .register(entries->entries.accept(BRINE_SHRIMP_SWARM_SPAWN_EGG));
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
                .register(entries->entries.accept(BUCKET_OF_BRINE_SHRIMP));
        // Placed in water by the stock; a spawn egg, a command or a bucket may put it in any.
        SpawnPlacements.register(BRINE_SHRIMP_SWARM,SpawnPlacementTypes.IN_WATER,Heightmap.Types.OCEAN_FLOOR,BrineShrimpSwarm::checkSpawnRules);
        SmallFaunaStock.bind("brine_shrimp_swarm",BRINE_SHRIMP_SWARM);
    }
    static void registerAttributes() {
        net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry.register(BRINE_SHRIMP_SWARM,BrineShrimpSwarm.createAttributes());
    }
}
