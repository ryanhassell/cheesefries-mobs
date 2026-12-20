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

/** VOLCANIC UNDERWORLD, VU-F3 / F-C. The lava lizard's entity type (heat-proof: {@code fireImmune()}), its spawn egg and the two lines that
 *  put it in the game: the registry and the stock's row. Called from {@code WorldgenContent} beside {@code SmallFaunaContent.register()}
 *  and from {@code RealisticWorldgen} (the attributes), like the other fauna.
 *
 *  AMBIENT and put down by {@link SmallFaunaStock} (the {@code lava_lizard} row: at most 4 in 32 x 32, a group of 1 to 3), never by
 *  vanilla's spawner. The hitbox is the SF lizard's. */
public final class LavaLizardContent {
    private LavaLizardContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    public static final EntityType<LavaLizard> LAVA_LIZARD=EntityType.Builder.of(LavaLizard::new,MobCategory.AMBIENT)
            .sized(.35F,.15F).eyeHeight(.1F).clientTrackingRange(8).fireImmune()
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("lava_lizard")));
    public static final Item LAVA_LIZARD_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("lava_lizard_spawn_egg"))).spawns(LAVA_LIZARD).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    public static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("lava_lizard"),LAVA_LIZARD);
        Registry.register(BuiltInRegistries.ITEM,id("lava_lizard_spawn_egg"),LAVA_LIZARD_SPAWN_EGG);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(LAVA_LIZARD_SPAWN_EGG));
        SpawnPlacements.register(LAVA_LIZARD,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,LavaLizard::checkLavaSpawnRules);
        SmallFaunaStock.bind("lava_lizard",LAVA_LIZARD);
    }
    public static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(LAVA_LIZARD,LavaLizard.createAttributes());
    }
}
