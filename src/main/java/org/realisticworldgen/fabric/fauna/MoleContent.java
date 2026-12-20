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
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** SMALL FAUNA 2.6 (SF2-12). The mole's entity type, its spawn egg, the {@link MolehillBlock} and its item, and the lines that put them in
 *  the game. {@code FaunaTwoContent}'s mole slot calls {@link #register()} and {@link #registerAttributes()}, one line each.
 *
 *  The type is MISC (ABUNDANCE: the stock's category; vanilla's spawner never rolls it), .35 by .2 (design 2.1). */
public final class MoleContent {
    private MoleContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    public static final EntityType<Mole> MOLE=EntityType.Builder.of(Mole::new,MobCategory.MISC)
            .sized(.35F,.2F).eyeHeight(.12F).clientTrackingRange(6)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("mole")));
    public static final Item MOLE_SPAWN_EGG=new SpawnEggItem(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("mole_spawn_egg"))).spawns(MOLE).dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.SPAWN_EGG));

    /** Loose dark earth: no tool, no drop, any block placed into its cell replaces it, and it is walked over. */
    public static final MolehillBlock MOLEHILL=new MolehillBlock(BlockBehaviour.Properties.of()
            .setId(ResourceKey.create(Registries.BLOCK,id("molehill"))).mapColor(MapColor.DIRT).strength(.1F)
            .sound(BlockSoundSets.GRAVEL).noOcclusion().randomTicks().replaceable().pushReaction(PushReaction.POPPED));

    public static void register() {
        Registry.register(BuiltInRegistries.BLOCK,id("molehill"),MOLEHILL);
        var item=new BlockItem(MOLEHILL,new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("molehill"))).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM,id("molehill"),item);
        item.registerBlocks(Item.BY_BLOCK,item);
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("mole"),MOLE);
        Registry.register(BuiltInRegistries.ITEM,id("mole_spawn_egg"),MOLE_SPAWN_EGG);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(MOLE_SPAWN_EGG));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.NATURAL_BLOCKS).register(entries->entries.accept(item));
        // Put down by the stock at a molehill; an egg or a command may put it anywhere.
        SpawnPlacements.register(MOLE,SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,Mole::checkSpawnRules);
        SmallFaunaStock.bind("mole",MOLE);
    }
    public static void registerAttributes() {FabricDefaultAttributeRegistry.register(MOLE,Mole.createAttributes());}
}
