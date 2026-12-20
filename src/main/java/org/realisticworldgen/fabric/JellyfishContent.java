package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.levelgen.Heightmap;

public final class JellyfishContent {
    private JellyfishContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** R212. Cassiopea, half a block across and a quarter high. Water ambient, like the reef fish it shares the bay with: it
     *  counts against their cap and goes when the player is far away. Spawned on the IN_WATER rule, in the bay biome only (its
     *  spawner list), with a spawn cost so a group lies loosely spread and a bay never fills with them. */
    public static final EntityType<UpsideDownJellyfish> UPSIDE_DOWN_JELLYFISH=EntityType.Builder.of(UpsideDownJellyfish::new,MobCategory.WATER_AMBIENT)
            .sized(.5F,.25F).eyeHeight(.15F).clientTrackingRange(6)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("upside_down_jellyfish")));
    public static final Item UPSIDE_DOWN_JELLYFISH_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("upside_down_jellyfish_spawn_egg"))).spawns(UPSIDE_DOWN_JELLYFISH).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("upside_down_jellyfish"),UPSIDE_DOWN_JELLYFISH);
        Registry.register(BuiltInRegistries.ITEM,id("upside_down_jellyfish_spawn_egg"),UPSIDE_DOWN_JELLYFISH_SPAWN_EGG);
        // Vanilla's own table, as Fabric's mob builder fills it; written here so the in-memory tests, which have no mixins,
        // register the same way the game does.
        SpawnPlacements.register(UPSIDE_DOWN_JELLYFISH,SpawnPlacementTypes.IN_WATER,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,UpsideDownJellyfish::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(UPSIDE_DOWN_JELLYFISH_SPAWN_EGG));
    }
    /** The jellyfish's attributes, through Fabric's registry, which reaches vanilla's table by a mixin accessor and so is called
     *  from the mod initializer only, never from WorldgenContent.register, which the in-memory tests call without mixins. */
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(UPSIDE_DOWN_JELLYFISH,UpsideDownJellyfish.createAttributes());
    }
}
