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
import org.realisticworldgen.fabric.mob.MobSpawns;

/** Bank placement is scheduled by LandStock. */
public final class PlatypusContent {
    private PlatypusContent() {}
    private static final Identifier ID = Identifier.fromNamespaceAndPath(RealisticWorldgen.ID, "platypus");
    private static final Identifier EGG_ID = Identifier.fromNamespaceAndPath(RealisticWorldgen.ID, "platypus_spawn_egg");
    public static final EntityType<Platypus> PLATYPUS = EntityType.Builder.of(Platypus::new, MobCategory.CREATURE)
            .sized(.55F, .31F).eyeHeight(.19F).clientTrackingRange(8).build(ResourceKey.create(Registries.ENTITY_TYPE, ID));
    public static final Item EGG = new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM, EGG_ID)).spawns(PLATYPUS).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE, ID, PLATYPUS);
        Registry.register(BuiltInRegistries.ITEM, EGG_ID, EGG);
        SpawnPlacements.register(PLATYPUS, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                (type, level, reason, pos, random) -> MobSpawns.onOtterBank(level, pos));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries -> entries.accept(EGG));
    }

    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(PLATYPUS, Platypus.createAttributes());
    }
}
