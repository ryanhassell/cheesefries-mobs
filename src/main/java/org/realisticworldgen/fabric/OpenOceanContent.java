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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;

/** R348. What the warm and temperate open sea has that vanilla does not: the flying fish ({@link FlyingFish}), and the catch
 *  it leaves in the boat that drew it.
 *
 *  The spawn is deliberately in two halves (R202). Vanilla's coarse gate is the biome's spawner list, added here to the warm
 *  and temperate ocean biomes and to none of the cold ones, because a spawner list is all vanilla has to say where an animal
 *  lives. The fine gate is the mod's own, {@link org.realisticworldgen.planet.FlyingFishWater} read at the column through
 *  {@link FlyingFish#checkSpawnRules}: the model's own sea-surface temperature and depth, which is what actually decides
 *  where flying fish are, and which a biome cannot say because {@code minecraft:ocean} is every sea from the tropics to the
 *  ice. The census in AnimalWatersMain reads the same rule offline. */
public final class OpenOceanContent {
    private OpenOceanContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** R348, second pass. SMALLER THAN A COD, which is the point: vanilla's cod is .5 by .3 with a fifteen-unit model, and
     *  this is .35 by .25 with an eleven-unit one, so a school reads as a scatter of glints and not as a shoal of planks.
     *  Water ambient, like the cod it shares the water with: it counts against their cap and goes when a player is far off.
     *  Tracked further than an animal this size would otherwise be, because a flight carries it well clear of the boat. */
    public static final EntityType<FlyingFish> FLYING_FISH=EntityType.Builder.of(FlyingFish::new,MobCategory.WATER_AMBIENT)
            .sized(.35F,.25F).eyeHeight(.15F).clientTrackingRange(10)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("flying_fish")));
    public static final Item FLYING_FISH_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("flying_fish_spawn_egg"))).spawns(FLYING_FISH).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** R302, the use. A flying fish is food, and it is the food a player gets for working out the trick with the light: raw
     *  it is a cod's two points, cooked it is a cod's five. Nothing rarer than that -- the point is that a lantern lashed to
     *  a boat feeds a crossing. */
    public static final Item RAW_FLYING_FISH=new Item(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("raw_flying_fish")))
            .food(FoodRules.plain(2, .1F)));
    public static final Item COOKED_FLYING_FISH=new Item(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("cooked_flying_fish")))
            .food(FoodRules.plain(5, .6F)));

    /** The warm and temperate oceans, and not one cold or frozen one. The fine rule refuses the rest of what these hold. */
    static final java.util.List<ResourceKey<net.minecraft.world.level.biome.Biome>> OCEANS=java.util.List.of(
            Biomes.WARM_OCEAN,Biomes.LUKEWARM_OCEAN,Biomes.DEEP_LUKEWARM_OCEAN,Biomes.OCEAN,Biomes.DEEP_OCEAN);

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("flying_fish"),FLYING_FISH);
        Registry.register(BuiltInRegistries.ITEM,id("flying_fish_spawn_egg"),FLYING_FISH_SPAWN_EGG);
        Registry.register(BuiltInRegistries.ITEM,id("raw_flying_fish"),RAW_FLYING_FISH);
        Registry.register(BuiltInRegistries.ITEM,id("cooked_flying_fish"),COOKED_FLYING_FISH);
        // Written here rather than left to Fabric's mob builder so the in-memory tests, which have no mixins, register the
        // same way the game does.
        SpawnPlacements.register(FLYING_FISH,SpawnPlacementTypes.IN_WATER,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,FlyingFish::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(FLYING_FISH_SPAWN_EGG));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(entries->{
            entries.accept(RAW_FLYING_FISH);entries.accept(COOKED_FLYING_FISH);
        });
    }
    /** The biome half of the spawn, through Fabric's biome modification, which reaches vanilla's biomes at data load and so
     *  is called from the mod initializer only -- never from WorldgenContent.register, which the in-memory tests call. A
     *  school of four to eight: they go up together, so they must have arrived together. */
    public static void registerSpawns() {
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(OCEANS),MobCategory.WATER_AMBIENT,FLYING_FISH,14,4,8);
    }
    /** The fish's attributes, through Fabric's registry, which reaches vanilla's table by a mixin accessor: initializer only. */
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(FLYING_FISH,FlyingFish.createAttributes());
    }
}
