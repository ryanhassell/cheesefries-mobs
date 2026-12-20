package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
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

/** R291, R292. The life of the dark water under the ground: the blind cave fish and the cave olm.
 *
 *  <h2>Two layers of spawning, as everywhere else in this mod (R202)</h2>
 *  The COARSE layer is a biome's {@code underground_water_creature} list -- the subterranean river of R201 and the
 *  anchialine cave of R275, both of them this mod's own biomes, so the lists are written into their biome JSON rather
 *  than bolted on with a biome modification. (The anchialine cave's list was left EMPTY when R275 landed, with a
 *  comment saying it was waiting for exactly these two animals.) The FINE layer is
 *  {@link org.realisticworldgen.fabric.mob.MobSpawns#inCaveWater}, which asks the model's own hydrology at the block:
 *  is this water a cave river's or an anchialine system's, is it STILL (the olm) or any of it (the fish), and, where
 *  there is a halocline, is this the salt under it (the fish) rather than the fresh lens over it.
 *
 *  A biome list alone could not say any of that. The subterranean river biome covers a passage's dry floor and its
 *  roof as well as its water, and the anchialine cave biome covers both sides of its own halocline; the animals belong
 *  to one part of each and the model is the only thing that knows which.
 *
 *  <h2>What a player gets (R302)</h2>
 *  Two items, and they are the two halves of one loop. The BUCKET carries blind cave fish, so a player can take a cave
 *  animal with him and put it back in the water somewhere else -- and pouring one into a still pool is how an olm is
 *  found, because the olm comes for it. The BOTTLE OF OLM MUCUS is what he gets for finding one, and he gets it
 *  without killing it: a glass bottle against a live olm, and Regeneration brewed from what comes off its skin. */
public final class CaveWaterLife {
    private CaveWaterLife() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** R291. A blind cave fish: the length of a hand, and SMALLER THAN A COD on purpose -- .4 by .25 against a cod's .5
     *  by .3 -- because a cave fish is a thing a player nearly misses. An underground water creature, which is vanilla's
     *  own category for the deep flooded caves, so it counts against the glow squid's cap and not against the sea's. */
    public static final EntityType<BlindCaveFish> BLIND_CAVE_FISH=EntityType.Builder.of(BlindCaveFish::new,MobCategory.UNDERGROUND_WATER_CREATURE)
            .sized(.5F,.3F).eyeHeight(.16F).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("blind_cave_fish")));
    public static final Item BLIND_CAVE_FISH_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("blind_cave_fish_spawn_egg"))).spawns(BLIND_CAVE_FISH).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    /** R302. A bucket of blind cave fish, which is vanilla's own bucket behaviour and not a second copy of it: the
     *  animal is {@link net.minecraft.world.entity.Bucketable} through {@code AbstractFish}, and this is the item.
     *  Poured out, the fish keeps every habit it had -- it will still face the current and still flinch from a torch --
     *  and any cave olm within reach comes for it. */
    public static final Item BUCKET_OF_BLIND_CAVE_FISH=new MobBucketItem(BLIND_CAVE_FISH,Fluids.WATER,SoundEvents.BUCKET_EMPTY_FISH,
            new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("bucket_of_blind_cave_fish"))).stacksTo(1));

    /** R292. A cave olm: long and low. A block long and a third of a block tall, which is the model's own sixteen
     *  units nose to tail-tip laid in a box that is nearly all floor -- so it reads as something LYING on the bottom
     *  rather than as something standing on it. */
    public static final EntityType<CaveOlm> CAVE_OLM=EntityType.Builder.of(CaveOlm::new,MobCategory.UNDERGROUND_WATER_CREATURE)
            .sized(1.0F,.32F).eyeHeight(.18F).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("cave_olm")));
    public static final Item CAVE_OLM_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("cave_olm_spawn_egg"))).spawns(CAVE_OLM).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));
    /** R292, R302. The brewing ingredient the search is worth. An olm regrows a lost limb, so what its mucus brews is
     *  REGENERATION -- the same potion a ghast tear gives, reached by a different and entirely Overworld road: find a
     *  thing that lies on the bottom of a black pool and hold a glass bottle against it. The recipe is data, under
     *  {@code data/realistic_worldgen/recipe/brewing}, because 26.3 made brewing data-driven. */
    public static final Item BOTTLE_OF_OLM_MUCUS=new Item(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("bottle_of_olm_mucus"))).stacksTo(16));

    /** R291. Blind cave fish come in small shoals -- two to four -- because a single fish in a passage reads as a bug
     *  and a shoal all facing one way is the thing that tells a player which way the water runs. */
    static final int FISH_WEIGHT=14,FISH_LEAST=2,FISH_MOST=4;
    /** R292. One olm, rarely: a fifth of the fish's weight (ABUNDANCE 2.4: 1 to 3). "Rare" is this number and the still-water rule together --
     *  a cave river's running channel is most of its water and carries none at all. */
    static final int OLM_WEIGHT=3,OLM_LEAST=1,OLM_MOST=1;

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("blind_cave_fish"),BLIND_CAVE_FISH);
        Registry.register(BuiltInRegistries.ITEM,id("blind_cave_fish_spawn_egg"),BLIND_CAVE_FISH_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("bucket_of_blind_cave_fish"),BUCKET_OF_BLIND_CAVE_FISH);
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("cave_olm"),CAVE_OLM);
        Registry.register(BuiltInRegistries.ITEM,id("cave_olm_spawn_egg"),CAVE_OLM_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("bottle_of_olm_mucus"),BOTTLE_OF_OLM_MUCUS);
        // Vanilla's own placement table, as Fabric's mob builder fills it; written here so the in-memory tests, which
        // have no mixins, register the same way the game does.
        SpawnPlacements.register(BLIND_CAVE_FISH,SpawnPlacementTypes.IN_WATER,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                BlindCaveFish::checkSpawnRules);
        SpawnPlacements.register(CAVE_OLM,SpawnPlacementTypes.IN_WATER,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                CaveOlm::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->{
            entries.accept(BLIND_CAVE_FISH_SPAWN_EGG);entries.accept(CAVE_OLM_SPAWN_EGG);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries->
                entries.accept(BUCKET_OF_BLIND_CAVE_FISH));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS).register(entries->
                entries.accept(BOTTLE_OF_OLM_MUCUS));
    }

    /** The coarse layer, for the biomes this mod does NOT own. The subterranean river and the anchialine cave carry
     *  these two animals in their own biome JSON; a flooded cave of vanilla's making is a place a cave fish could
     *  honestly be, and the fine rule refuses every column of it that no cave river or anchialine system reaches --
     *  which, on a planet of this mod, is all of them that are not one of ours anyway. Reaching vanilla's biomes at
     *  data load, so it is the initializer's and never WorldgenContent's. */
    public static void registerSpawns() {
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(net.minecraft.world.level.biome.Biomes.DRIPSTONE_CAVES,
                        net.minecraft.world.level.biome.Biomes.LUSH_CAVES,net.minecraft.world.level.biome.Biomes.DEEP_DARK),
                MobCategory.UNDERGROUND_WATER_CREATURE,BLIND_CAVE_FISH,FISH_WEIGHT,FISH_LEAST,FISH_MOST);
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(net.minecraft.world.level.biome.Biomes.DRIPSTONE_CAVES,
                        net.minecraft.world.level.biome.Biomes.LUSH_CAVES),
                MobCategory.UNDERGROUND_WATER_CREATURE,CAVE_OLM,OLM_WEIGHT,OLM_LEAST,OLM_MOST);
    }
    /** Attributes reach vanilla's table by a mixin accessor: initializer only. */
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(BLIND_CAVE_FISH,BlindCaveFish.createAttributes());
        FabricDefaultAttributeRegistry.register(CAVE_OLM,CaveOlm.createAttributes());
    }
}
