package org.realisticworldgen.fabric;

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

/** R296. The sea otter of a kelp forest, and everything the shells it drops become.
 *
 *  The spawn is in two halves, as R202 asks. The coarse gate is the kelp forest biome's own spawner list, which is already
 *  causal -- that biome is placed by {@link org.realisticworldgen.planet.KelpForests} and exists nowhere else -- and the
 *  fine gate is {@link org.realisticworldgen.planet.SeaOtterRafts} in {@link SeaOtter#checkSpawnRules}: the depth, because
 *  a forest standing in forty metres of water is a forest no otter can reach the floor of. A spawn cost keeps a raft a raft
 *  rather than a crowd. */
public final class SeaOtterMob {
    private SeaOtterMob() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** R296. A block and a half long nose to tail, and about half a block through: water creature, like the dolphin and the
     *  squid, because an otter is not ambient scenery and must persist near a player who is watching one work. */
    public static final EntityType<SeaOtter> SEA_OTTER=EntityType.Builder.of(SeaOtter::new,MobCategory.WATER_CREATURE)
            .sized(.9F,.6F).eyeHeight(.45F).clientTrackingRange(10)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("sea_otter")));
    public static final Item SEA_OTTER_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("sea_otter_spawn_egg"))).spawns(SEA_OTTER).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("sea_otter"),SEA_OTTER);
        Registry.register(BuiltInRegistries.ITEM,id("sea_otter_spawn_egg"),SEA_OTTER_SPAWN_EGG);
        SpawnPlacements.register(SEA_OTTER,SpawnPlacementTypes.IN_WATER,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,SeaOtter::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(SEA_OTTER_SPAWN_EGG));
    }
    /** The otter's attributes, through Fabric's registry, which reaches vanilla's table by a mixin accessor: initializer only. */
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(SEA_OTTER,SeaOtter.createAttributes());
    }
}
