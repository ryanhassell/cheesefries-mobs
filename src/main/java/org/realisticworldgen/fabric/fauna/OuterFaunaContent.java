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
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** The Nether and End fauna have no Overworld substitutes. */
public final class OuterFaunaContent {
    private OuterFaunaContent() {}

    // Collision covers the body of each native-size model, excluding thin wings, flames and horns.
    public enum Species {
        // Width, height and eye line in blocks, followed by habitat, flight, health and speed.
        PYRE_WISP(.50F, .86F, .34F, true,true, 3, .115),
        FURNACE_MAW(1.35F, .88F, .56F, true,false, 8, .215),
        GEODE_MIMIC(.86F, .81F, .31F, true,false, 5, .145),
        SOUL_LANTERN(.64F, 1.20F, .65F, true,true, 5, .085),
        BASALT_SENTINEL(1.53F, 2.19F, 1.84F, true,false, 12, .15),
        VEILWING(1.55F, .76F, .32F, false,true, 10, .175),
        ASTRAL_BELL(1F, 1.42F, 1.05F, false,true, 5, .062),
        CHORUS_ORACLE(.75F, 1.16F, .57F, false,false, 4, .18),
        RIFT_BOUND(.97F, 1.72F, 1.22F, false,false, 6, .28),
        STAR_WEAVER(.76F, .62F, .34F, false,true, 3, .13);

        public final String path;
        public final Identifier id;
        public final boolean nether, flying;
        final double health, speed;
        public final float width, height, eye;

        Species(float width, float height, float eye, boolean nether, boolean flying, double health, double speed) {
            this.path = name().toLowerCase(Locale.ROOT);
            this.id = Identifier.fromNamespaceAndPath(RealisticWorldgen.ID, path);
            this.nether = nether;
            this.flying = flying;
            this.health = health;
            this.speed = speed;
            this.width = width;
            this.height = height;
            this.eye = eye;
        }

        public EntityType<OuterFauna> type() { return TYPES.get(this); }

        private EntityType<OuterFauna> buildType() {
            var builder = EntityType.Builder.<OuterFauna>of((type, level) -> new OuterFauna(type, level, this),
                    MobCategory.AMBIENT)
                    .sized(width, height).eyeHeight(eye).clientTrackingRange(7);
            if (nether) builder.fireImmune();
            return builder.build(ResourceKey.create(Registries.ENTITY_TYPE, id));
        }

        private Item egg() {
            return new SpawnEggItem(new Item.Properties()
                    .setId(ResourceKey.create(Registries.ITEM, id.withSuffix("_spawn_egg")))
                    .spawns(type()).dispensed(DispenseBehaviorIds.SPAWN_EGG));
        }
    }

    // Reading model metadata must not construct game registry entries.
    private static final Map<Species, EntityType<OuterFauna>> TYPES = Arrays.stream(Species.values())
            .collect(Collectors.toUnmodifiableMap(species -> species, Species::buildType));
    private static final Set<String> IDS = Arrays.stream(Species.values()).map(s -> s.path).collect(Collectors.toUnmodifiableSet());
    public static Set<String> ids() { return IDS; }

    public static void register() {
        for (var species : Species.values()) {
            if (BuiltInRegistries.ENTITY_TYPE.containsKey(species.id)) continue;
            Registry.register(BuiltInRegistries.ENTITY_TYPE, species.id, species.type());
            var egg = Registry.register(BuiltInRegistries.ITEM, species.id.withSuffix("_spawn_egg"), species.egg());
            SpawnPlacements.register(species.type(), SpawnPlacementTypes.ON_GROUND,
                    Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, DimensionWildlife::canSpawn);
            CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS)
                    .register(tab -> tab.accept(egg));
        }
    }

    public static void registerAttributes() {
        for (var species : Species.values())
            FabricDefaultAttributeRegistry.register(species.type(), OuterFauna.attributes(species));
    }
}
