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
import org.realisticworldgen.fabric.bird.LevelClock;

public final class RockDoveContent {
    private RockDoveContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    public static final EntityType<RockDoveFlock> ROCK_DOVE=EntityType.Builder.<RockDoveFlock>of(RockDoveFlock::new,MobCategory.MISC)
            .sized(.4F,.4F).eyeHeight(.3F).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("rock_dove")));
    public static final Item ROCK_DOVE_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("rock_dove_spawn_egg"))).spawns(ROCK_DOVE).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("rock_dove"),ROCK_DOVE);
        Registry.register(BuiltInRegistries.ITEM,id("rock_dove_spawn_egg"),ROCK_DOVE_SPAWN_EGG);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(ROCK_DOVE_SPAWN_EGG));
        SpawnPlacements.register(ROCK_DOVE,SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,(t,l,r,p,rnd)->true);
        SmallFaunaStock.bind("rock_dove",ROCK_DOVE);
        LevelClock.FLEDGER=RockDoveFlock.fledger(LevelClock.FLEDGER);
    }
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(ROCK_DOVE,RockDoveFlock.createAttributes());
    }
}
