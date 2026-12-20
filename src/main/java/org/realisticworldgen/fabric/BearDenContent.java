package org.realisticworldgen.fabric;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;

/** Bear materials and the antlers dropped by red deer. Dens use only vanilla blocks. */
public final class BearDenContent {
    private BearDenContent() {}
    private static Identifier id(String path) {return Identifier.fromNamespaceAndPath(RealisticWorldgen.ID,path);}
    public static final DenScatterBlock ANTLER_SHED=new DenScatterBlock.Two(
            BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.BONE_BLOCK)
                    .setId(ResourceKey.create(Registries.BLOCK,id("antler_shed"))).instabreak().noCollision().noOcclusion()
                    .pushReaction(PushReaction.POPPED));

    private static BlockItem registerBlockItem(String name,Block block) {
        Registry.register(BuiltInRegistries.BLOCK,id(name),block);
        var item=new BlockItem(block,new Item.Properties().setId(ResourceKey.create(Registries.ITEM,id(name))).useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM,id(name),item);item.registerBlocks(Item.BY_BLOCK,item);
        return item;
    }

    public static final Item BEAR_HIDE=new Item(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("bear_hide"))));
    public static final Item BEAR_FAT=new Item(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("bear_fat"))));
    /** Ticks a piece of rendered fat burns: 900, which is four and a half items smelted. Coal is 1600 for eight items;
     *  this is worse per item than coal and far better than anything else an animal gives, which is the right place for
     *  it -- a reason to hunt, not a reason to stop mining. */
    public static final int RENDERED_BURN=900;
    /** The long-burning fuel R304 asks for. */
    public static final Item RENDERED_BEAR_FAT=new Item(new Item.Properties()
            .setId(ResourceKey.create(Registries.ITEM,id("rendered_bear_fat")))
            // R267. 26.3 carries a fuel's burn time on the item as the minecraft:cooking_fuel component; Fabric dropped
            // the FuelValueEvents builder this used. Same RENDERED_BURN ticks, at the ordinary smelting speed.
            .component(net.minecraft.core.component.DataComponents.COOKING_FUEL,
                    new net.minecraft.world.item.component.CookingFuel(
                            new net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt.Constant(RENDERED_BURN),
                            new net.minecraft.world.level.storage.loot.providers.number.floats.ResolvableFloat.Constant(1F))));

    static void register() {
        Registry.register(BuiltInRegistries.ITEM,id("bear_hide"),BEAR_HIDE);
        Registry.register(BuiltInRegistries.ITEM,id("bear_fat"),BEAR_FAT);
        Registry.register(BuiltInRegistries.ITEM,id("rendered_bear_fat"),RENDERED_BEAR_FAT);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS).register(entries->{
            entries.accept(BEAR_HIDE);entries.accept(BEAR_FAT);entries.accept(RENDERED_BEAR_FAT);
        });
        var antler=registerBlockItem("antler_shed",ANTLER_SHED);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.NATURAL_BLOCKS).register(entries->entries.accept(antler));
    }
}
