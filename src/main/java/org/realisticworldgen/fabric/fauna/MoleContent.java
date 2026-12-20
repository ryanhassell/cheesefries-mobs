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

/** The mole, its spawn egg and placement on soft soil. */
public final class MoleContent {
    private MoleContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    public static final EntityType<Mole> MOLE=EntityType.Builder.of(Mole::new,MobCategory.MISC)
            .sized(.35F,.2F).eyeHeight(.12F).clientTrackingRange(6)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("mole")));
    public static final Item MOLE_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("mole_spawn_egg"))).spawns(MOLE).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    public static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("mole"),MOLE);
        Registry.register(BuiltInRegistries.ITEM,id("mole_spawn_egg"),MOLE_SPAWN_EGG);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(MOLE_SPAWN_EGG));
        SpawnPlacements.register(MOLE,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,Mole::checkSpawnRules);
        SmallFaunaStock.bind("mole",MOLE);
    }
    public static void registerAttributes() {FabricDefaultAttributeRegistry.register(MOLE,Mole.createAttributes());}
}
