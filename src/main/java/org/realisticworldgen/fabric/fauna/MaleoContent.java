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

public final class MaleoContent {
    private MaleoContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    public static final EntityType<Maleo> MALEO=EntityType.Builder.<Maleo>of(MaleoHatch::create,MobCategory.MISC)
            .sized(.4F,.6F).eyeHeight(.51F).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("maleo")));
    public static final Item MALEO_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("maleo_spawn_egg"))).spawns(MALEO).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    public static final MaleoNestBlock GROUND=new MaleoNestBlock(net.minecraft.world.level.block.state.BlockBehaviour.Properties
            .ofFullCopy(net.minecraft.world.level.block.Blocks.COARSE_DIRT)
            .setId(ResourceKey.create(Registries.BLOCK,id("maleo_nesting_ground"))).randomTicks());

    static void register() {
        Registry.register(BuiltInRegistries.BLOCK,id("maleo_nesting_ground"),GROUND);
        org.realisticworldgen.fabric.mob.NaturalSite.allow(state->state.is(GROUND));
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("maleo"),MALEO);
        Registry.register(BuiltInRegistries.ITEM,id("maleo_spawn_egg"),MALEO_SPAWN_EGG);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(MALEO_SPAWN_EGG));
        SpawnPlacements.register(MALEO,SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,(t,l,r,p,rnd)->true);
        SmallFaunaStock.bind("maleo",MALEO);
    }
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(MALEO,Maleo.createAttributes(10,.23));
    }
}
