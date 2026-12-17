package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import org.realisticworldgen.fabric.RealisticWorldgen;
import org.realisticworldgen.planet.PlanetModel;

public final class LionContent {
    private LionContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    public static final SoundEvent ROAR=SoundEvent.createVariableRangeEvent(id("mob.lion.roar"));
    public static final SoundEvent GROWL=SoundEvent.createVariableRangeEvent(id("mob.lion.growl"));
    public static final SoundEvent HUFF=SoundEvent.createVariableRangeEvent(id("mob.lion.huff"));
    public static final SoundEvent MEW=SoundEvent.createVariableRangeEvent(id("mob.lion.cub.mew"));
    public static final SoundEvent PURR=SoundEvent.createVariableRangeEvent(id("mob.lion.purr_breath"));

    /** Savanna pride. The male and cub have their own dimensions. */
    public static final EntityType<Lion> LION=EntityType.Builder.of(Lion::new,MobCategory.CREATURE)
            .sized(.9F,1.1F).eyeHeight(.95F).clientTrackingRange(12)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("lion")));
    public static final Item LION_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("lion_spawn_egg"))).spawnEgg(LION));

    public static boolean prideColumn(PlanetModel planet,int x,int z) {
        return GiraffeContent.giraffeColumn(planet,x,z);
    }

    /** Called from {@code BigFaunaContent.register()}. */
    public static void register() {
        // Idempotent (as the saiga is): a test that boots the registries and then calls BigFaunaContent.register() must not hit the frozen registry.
        if(BuiltInRegistries.ENTITY_TYPE.containsKey(id("lion"))) return;
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("lion"),LION);
        Registry.register(BuiltInRegistries.ITEM,id("lion_spawn_egg"),LION_SPAWN_EGG);
        Registry.register(BuiltInRegistries.SOUND_EVENT,ROAR.location(),ROAR);
        Registry.register(BuiltInRegistries.SOUND_EVENT,GROWL.location(),GROWL);
        Registry.register(BuiltInRegistries.SOUND_EVENT,HUFF.location(),HUFF);
        Registry.register(BuiltInRegistries.SOUND_EVENT,MEW.location(),MEW);
        Registry.register(BuiltInRegistries.SOUND_EVENT,PURR.location(),PURR);
        SpawnPlacements.register(LION,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,Lion::checkSpawnRules);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(LION_SPAWN_EGG));
    }
    /** Called from {@code BigFaunaContent.registerAttributes()}. */
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(LION,Lion.createAttributes());
    }
}
