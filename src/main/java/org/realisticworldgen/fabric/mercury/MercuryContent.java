package org.realisticworldgen.fabric.mercury;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.fabric.mob.MobSpawns;
import org.realisticworldgen.planet.MercuryCaves;

public final class MercuryContent {
    private MercuryContent() {}

    private static Identifier id(String name) {
        return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID, name);
    }

    private static final Identifier LURKER_ID = id("quicksilver_lurker");
    private static final ResourceKey<Biome> CAVES = ResourceKey.create(Registries.BIOME, id("mercury_caves"));
    public static final EntityType<QuicksilverLurker> LURKER =
            EntityType.Builder.of(QuicksilverLurker::new, MobCategory.MONSTER)
                    .sized(.84F, .71F).eyeHeight(.42F).clientTrackingRange(8)
                    .build(ResourceKey.create(Registries.ENTITY_TYPE, LURKER_ID));
    private static final Identifier EGG_ID = id("quicksilver_lurker_spawn_egg");
    public static final Item EGG = new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM, EGG_ID)).spawns(LURKER).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    public static Holder<MobEffect> POISONING;

    public static void register() {
        POISONING = Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, id("mercury_poisoning"), new MercuryPoisoning());
        Registry.register(BuiltInRegistries.ENTITY_TYPE, LURKER_ID, LURKER);
        Registry.register(BuiltInRegistries.ITEM, EGG_ID, EGG);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries -> entries.accept(EGG));
        SpawnPlacements.register(LURKER, SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, MercuryContent::canSpawn);
    }

    public static void registerSpawns() {
        FabricDefaultAttributeRegistry.register(LURKER, QuicksilverLurker.attributes());
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(CAVES), MobCategory.MONSTER, LURKER, 45, 1, 2);
    }

    static boolean canSpawn(EntityType<QuicksilverLurker> type, ServerLevelAccessor level, EntitySpawnReason reason,
                            BlockPos pos, RandomSource random) {
        if (level.getDifficulty() == Difficulty.PEACEFUL) return false;
        if (reason == EntitySpawnReason.SPAWN_ITEM_USE || reason == EntitySpawnReason.COMMAND) return true;
        if (!level.getBiome(pos).is(CAVES) || level.canSeeSky(pos) || !level.getFluidState(pos).isEmpty()) return false;
        // Biome cells straddle chamber walls. Verify the feet are inside the actual cave.
        var planet = MobSpawns.planet(level);
        return planet != null && MercuryCaves.of(planet).claims(pos.getX(), pos.getY(), pos.getZ())
                && Mob.checkMobSpawnRules(type, level, reason, pos, random);
    }
}
