package org.realisticworldgen.fabric.fauna;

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
import org.realisticworldgen.fabric.RealisticWorldgen;

/** SMALL FAUNA 2.23 (SF2-29). The octopus's entity type and spawn egg, and the lines that put it in the game: the registry, the
 *  creative tab, the spawn placement and the stock's row. {@link FaunaTwoContent}'s octopus slot calls {@link #register()} and
 *  {@link #registerAttributes()}, one line each. No bucket, no food, no drop (2.0.5: an octopus in a bucket makes no sense here).
 *
 *  The type is MISC like every stocked small animal (ABUNDANCE): vanilla's spawner never rolls for it (no biome lists it; the stock
 *  does), the category only sets despawn, and the stock marks what it puts down as not persistent. */
public final class OctopusContent {
    private OctopusContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** 2.1: a hitbox of .8 by .5 (1.5 cods across). */
    public static final EntityType<Octopus> OCTOPUS=EntityType.Builder.of(Octopus::new,MobCategory.MISC)
            .sized(.8F,.5F).eyeHeight(.3F).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("octopus")));
    public static final Item OCTOPUS_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("octopus_spawn_egg"))).spawns(OCTOPUS).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    public static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("octopus"),OCTOPUS);
        Registry.register(BuiltInRegistries.ITEM,id("octopus_spawn_egg"),OCTOPUS_SPAWN_EGG);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(OCTOPUS_SPAWN_EGG));
        // Placed on a rock bed by the stock (Spot.BED); an egg may put it in any water.
        SpawnPlacements.register(OCTOPUS,SpawnPlacementTypes.IN_WATER,Heightmap.Types.OCEAN_FLOOR,Octopus::checkSpawnRules);
        SmallFaunaStock.bind("octopus",OCTOPUS);
    }
    public static void registerAttributes() {FabricDefaultAttributeRegistry.register(OCTOPUS,Octopus.createAttributes());}
}
