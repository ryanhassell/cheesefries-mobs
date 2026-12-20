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

public final class MacawContent {
    private MacawContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    public static final EntityType<MacawFlock> MACAW=EntityType.Builder.<MacawFlock>of(MacawFlock::new,MobCategory.MISC)
            .sized(.4F,.4F).eyeHeight(.3F).clientTrackingRange(8)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("macaw")));
    public static final Item MACAW_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("macaw_spawn_egg"))).spawns(MACAW).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    public static final MacawNestBlock CLUTCH=new MacawNestBlock(net.minecraft.world.level.block.state.BlockBehaviour.Properties
            .of().strength(2F).sound(net.minecraft.world.level.block.sounds.BlockSoundSets.WOOD).ignitedByLava()
            .setId(ResourceKey.create(Registries.BLOCK,id("macaw_hollow"))).noOcclusion().randomTicks());

    static void register() {
        Registry.register(BuiltInRegistries.BLOCK,id("macaw_hollow"),CLUTCH);
        org.realisticworldgen.fabric.mob.NaturalSite.allow(state->
                state.getBlock() instanceof org.realisticworldgen.fabric.wood.TreeHollowBlock||state.is(CLUTCH));
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("macaw"),MACAW);
        Registry.register(BuiltInRegistries.ITEM,id("macaw_spawn_egg"),MACAW_SPAWN_EGG);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(MACAW_SPAWN_EGG));
        SpawnPlacements.register(MACAW,SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,(t,l,r,p,rnd)->true);
        SmallFaunaStock.bind("macaw",MACAW);
        LevelClock.FLEDGER=MacawFlock.fledger(LevelClock.FLEDGER);
    }
    static void registerAttributes() {
        FabricDefaultAttributeRegistry.register(MACAW,MacawFlock.createAttributes());
    }
}
