package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

/** R363, R364. The two animals of the frozen sea, and the one block one of them leaves behind.
 *
 *  THEY ARE REGISTERED TOGETHER BECAUSE THEY ARE ONE PLACE. The walrus and the narwhal are the shallow and the deep
 *  halves of exactly the same water -- {@link org.realisticworldgen.fabric.mob.MobSpawns#frozenSeaColumn}, the sea
 *  with a lid on it -- and a player who finds one is within a few hundred blocks of the other. Two content classes
 *  would be two copies of the biome list and two chances for the frozen coast to drift apart, which is the same
 *  argument {@link org.realisticworldgen.fabric.mob.MobSpawns} makes for the four seabirds sharing one rule.
 *
 *  The coarse gate is vanilla's frozen ocean and snowy beach, which is where the engine may try; the fine gate is
 *  each animal's own {@code checkSpawnRules}, which asks the planet model whether this particular column is what the
 *  requirement describes. A walrus is put down in ONES AND TWOS by the spawner and gathers itself into a heap by
 *  behaviour ({@link org.realisticworldgen.fabric.mob.HeapGoal}) rather than by being spawned in one: a heap that
 *  arrived pre-built would never argue about who lies where, and the arguing is the requirement. A narwhal comes
 *  down in a POD, because the pod is what keeps the breathing holes. */
public final class PackIceLife {
    private PackIceLife() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** R363. Three and a half metres of blubber: longer than a cow and half again as wide, and the heaviest thing
     *  that walks in this mod. The height is low because the animal has no legs to speak of -- what a walrus is,
     *  seen from the side, is a long low mass with a head at one end. */
    public static final EntityType<Walrus> WALRUS=EntityType.Builder.of(Walrus::new,MobCategory.CREATURE)
            .sized(1.7F,1.5F).eyeHeight(1.15F).clientTrackingRange(12)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("walrus")));
    public static final Item WALRUS_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("walrus_spawn_egg"))).spawns(WALRUS).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** R364. Four metres of whale and another two of tusk in front of it. Water creature, like the dolphin: a
     *  narwhal a player is watching through a hole must not despawn while they watch it. */
    public static final EntityType<Narwhal> NARWHAL=EntityType.Builder.of(Narwhal::new,MobCategory.WATER_CREATURE)
            .sized(1.1F,.9F).eyeHeight(.7F).clientTrackingRange(12)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("narwhal")));
    public static final Item NARWHAL_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("narwhal_spawn_egg"))).spawns(NARWHAL).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** The coarse filter: the frozen sea and the shores beside it. */
    static final java.util.List<ResourceKey<Biome>> FROZEN_COASTS=java.util.List.of(
            Biomes.SNOWY_BEACH,Biomes.STONY_SHORE,Biomes.FROZEN_OCEAN,Biomes.DEEP_FROZEN_OCEAN);
    static final java.util.List<ResourceKey<Biome>> FROZEN_SEA=java.util.List.of(
            Biomes.FROZEN_OCEAN,Biomes.DEEP_FROZEN_OCEAN,Biomes.COLD_OCEAN,Biomes.DEEP_COLD_OCEAN);

    /** Ones and twos for the walrus -- the heap is built by the animals and not by the spawner -- and a real pod for
     *  the narwhal, because one narwhal cannot be a pod and R364's whole behaviour is a pod's. */
    static final int WALRUS_WEIGHT=8,WALRUS_LEAST=2,WALRUS_MOST=4;
    static final int NARWHAL_WEIGHT=6,NARWHAL_LEAST=3,NARWHAL_MOST=6;

    // Ordinary ice limits vanilla ground spawns to polar bears. R363 also allows a walrus
    // on a floe. Require actual water under the ice, never a brittle roof or a dry drop.
    private static final SpawnPlacementType WALRUS_GROUND=new SpawnPlacementType() {
        @Override public BlockPos adjustSpawnPosition(LevelReader level,BlockPos pos) {
            return SpawnPlacementTypes.ON_GROUND.adjustSpawnPosition(level,pos);
        }
        @Override public boolean isSpawnPositionOk(LevelReader level,BlockPos pos,EntityType<?> type) {
            if(!level.hasChunkAt(pos)) return false;
            if(SpawnPlacementTypes.ON_GROUND.isSpawnPositionOk(level,pos,type)) return true;
            if(type!=WALRUS||!level.getWorldBorder().isWithinBounds(pos)
                    ||!level.getBlockState(pos.below()).is(Blocks.ICE)
                    ||!level.getBlockState(pos).isAir()||!level.getBlockState(pos.above()).isAir()) return false;
            var water=level.getBlockState(pos.below(2));
            return water.is(Blocks.WATER)&&water.getFluidState().isSource();
        }
    };

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("walrus"),WALRUS);
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("narwhal"),NARWHAL);
        Registry.register(BuiltInRegistries.ITEM,id("walrus_spawn_egg"),WALRUS_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("narwhal_spawn_egg"),NARWHAL_SPAWN_EGG);
        SpawnPlacements.register(WALRUS,WALRUS_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Walrus::checkSpawnRules);
        SpawnPlacements.register(NARWHAL,SpawnPlacementTypes.IN_WATER,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Narwhal::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->{
            entries.accept(WALRUS_SPAWN_EGG);entries.accept(NARWHAL_SPAWN_EGG);
        });
    }
    public static void registerSpawns() {
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(FROZEN_COASTS),MobCategory.CREATURE,WALRUS,
                WALRUS_WEIGHT,WALRUS_LEAST,WALRUS_MOST);
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(FROZEN_SEA),MobCategory.WATER_CREATURE,NARWHAL,
                NARWHAL_WEIGHT,NARWHAL_LEAST,NARWHAL_MOST);
    }
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(WALRUS,Walrus.createAttributes());
        FabricDefaultAttributeRegistry.register(NARWHAL,Narwhal.createAttributes());
    }
}
