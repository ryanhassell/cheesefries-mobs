package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.dispenser.DispenseBehaviorIds;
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

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/** The Nether and End fauna have no Overworld substitutes. */
public final class OuterFaunaContent {
    private OuterFaunaContent() {}

    public enum Species {
        PYRE_WISP(.34F,.43F, true,true, 3, .115),
        FURNACE_MAW(.60F,.41F, true,false, 8, .215),
        GEODE_MIMIC(.43F,.39F, true,false, 5, .145),
        SOUL_LANTERN(.39F,.64F, true,true, 5, .085),
        BASALT_SENTINEL(.51F,.77F, true,false, 12, .15),
        VEILWING(.98F,.32F, false,true, 10, .175),
        ASTRAL_BELL(.49F,.66F, false,true, 5, .062),
        CHORUS_ORACLE(.37F,.55F, false,false, 4, .18),
        RIFT_BOUND(.51F,.75F, false,false, 6, .28),
        STAR_WEAVER(.46F,.34F, false,true, 3, .13);

        public final String path;
        public final Identifier id;
        public final boolean nether, flying;
        final double health, speed;
        public final EntityType<OuterFauna> type;
        public final Item egg;

        Species(float width, float height, boolean nether, boolean flying, double health, double speed) {
            this.path = name().toLowerCase(Locale.ROOT);
            this.id = Identifier.fromNamespaceAndPath(RealisticWorldgen.ID, path);
            this.nether = nether;
            this.flying = flying;
            this.health = health;
            this.speed = speed;
            var builder = EntityType.Builder.<OuterFauna>of((type, level) -> new OuterFauna(type, level, this),
                    MobCategory.AMBIENT).sized(width, height).eyeHeight(height * .58F).clientTrackingRange(7);
            if (nether) builder.fireImmune();
            type = builder.build(ResourceKey.create(Registries.ENTITY_TYPE, id));
            egg = new SpawnEggItem(new Item.Properties()
                    .setId(ResourceKey.create(Registries.ITEM, id.withSuffix("_spawn_egg")))
                    .spawns(type).dispensed(DispenseBehaviorIds.SPAWN_EGG));
        }
    }

    private static final Set<String> IDS = Arrays.stream(Species.values()).map(s -> s.path).collect(Collectors.toUnmodifiableSet());
    public static Set<String> ids() { return IDS; }

    public static void register() {
        for (var species : Species.values()) {
            if (BuiltInRegistries.ENTITY_TYPE.containsKey(species.id)) continue;
            Registry.register(BuiltInRegistries.ENTITY_TYPE, species.id, species.type);
            Registry.register(BuiltInRegistries.ITEM, species.id.withSuffix("_spawn_egg"), species.egg);
            SpawnPlacements.register(species.type, SpawnPlacementTypes.ON_GROUND,
                    Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, DimensionWildlife::canSpawn);
            CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS)
                    .register(tab -> tab.accept(species.egg));
        }
    }

    public static void registerAttributes() {
        for (var species : Species.values())
            FabricDefaultAttributeRegistry.register(species.type, OuterFauna.attributes(species));
    }
}
