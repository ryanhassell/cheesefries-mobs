package org.realisticworldgen.fabric.fauna;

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
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** SMALL FAUNA 2.4 (SF2-10). The robin's entity type, spawn egg and registration, called from the {@code robin} slot of
 *  {@link FaunaTwoContent} (which stays free of static game state so a test can load it without a bootstrapped game).
 *
 *  Registering the type is what makes the generated woven clutches the robin's: {@code HollowTable.clutchSpecies} places a woven
 *  clutch of the cool temperate wood as ROBIN once {@code LevelClock.chickType(ROBIN)} finds this id (BIRDS-NESTS BN-13). */
public final class RobinContent {
    private RobinContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    /** 2.1: a hitbox of .35 by .4 (8 texels of body and 2 of bill, .7 chicken). MISC like every stocked type (ABUNDANCE): the stock
     *  puts it down, never vanilla's spawner. */
    public static final EntityType<Robin> ROBIN=EntityType.Builder.<Robin>of(Robin::new,MobCategory.MISC)
            .sized(.35F,.4F).eyeHeight(.3F).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("robin")));
    /** 2.0.5: no raw item, no bucket; a spawn egg only. */
    public static final Item ROBIN_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("robin_spawn_egg"))).spawns(ROBIN).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("robin"),ROBIN);
        Registry.register(BuiltInRegistries.ITEM,id("robin_spawn_egg"),ROBIN_SPAWN_EGG);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(ROBIN_SPAWN_EGG));
        // Put down by the stock on a lawn with old wood in reach; an egg or a command may put it anywhere.
        SpawnPlacements.register(ROBIN,SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,Robin::checkSpawnRules);
        SmallFaunaStock.bind("robin",ROBIN);
    }
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(ROBIN,Robin.createAttributes());
    }
}
