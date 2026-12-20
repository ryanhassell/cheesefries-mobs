package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import org.realisticworldgen.fabric.RealisticWorldgen;

/** PROSPECTING FAUNA 2 (PF-D2b, PF-D2c). The pocket gopher's mound block and item, and its entity type. The type is MISC, .25 by .2 (the page), and it
 *  has no spawn row and no egg: {@link GopherWorks} puts one at a new mound. */
public final class GopherContent {
    private GopherContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}

    public static final EntityType<PocketGopher> POCKET_GOPHER=EntityType.Builder.of(PocketGopher::new,MobCategory.MISC)
            .sized(.25F,.2F).eyeHeight(.12F).clientTrackingRange(6)
            .build(ResourceKey.create(Registries.ENTITY_TYPE,id("pocket_gopher")));

    /** Spoil of the rock below: no tool, a low chance of the family's cobble (the loot table), replaced by any block placed into its cell. */
    public static final GopherMoundBlock MOUND=new GopherMoundBlock(BlockBehaviour.Properties.of()
            .setId(ResourceKey.create(Registries.BLOCK,id("gopher_mound"))).mapColor(MapColor.DIRT).strength(.1F)
            .sound(BlockSoundSets.GRAVEL).noOcclusion().randomTicks().replaceable().pushReaction(PushReaction.POPPED));

    /** The cell rule of the page, {@code moundColumn}: the cell and the one above it are air, grass or dirt under it, sky over it (so farmland, a path and a plant refuse). */
    public static boolean moundColumn(Level level,BlockPos cell) {
        if(!level.isLoaded(cell)||!level.getBlockState(cell).isAir()||!level.getBlockState(cell.above()).isAir()) return false;
        var under=level.getBlockState(cell.below());
        return (under.is(Blocks.GRASS_BLOCK)||under.is(Blocks.DIRT))&&level.canSeeSky(cell);
    }

    public static void register() {
        Registry.register(BuiltInRegistries.BLOCK,id("gopher_mound"),MOUND);
        var item=new BlockItem(MOUND,new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("gopher_mound"))).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM,id("gopher_mound"),item);
        item.registerBlocks(Item.BY_BLOCK,item);
        Registry.register(BuiltInRegistries.ENTITY_TYPE,id("pocket_gopher"),POCKET_GOPHER);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.NATURAL_BLOCKS).register(entries->entries.accept(item));
    }
    public static void registerAttributes() {FabricDefaultAttributeRegistry.register(POCKET_GOPHER,PocketGopher.createAttributes());}
}
