package org.realisticworldgen.fabric.fauna;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Pages belong to one physical book. Sighting records still belong to the player. */
public final class NaturalistTable {
    private NaturalistTable() {}

    private static final String SPECIES="cheesefries_mobs:page_species";
    private static final String PAGES="cheesefries_mobs:bound_pages";
    private static final String LAST="cheesefries_mobs:last_page";
    static final Identifier TABLE_ID=Identifier.parse("realistic_worldgen:naturalist_table");
    private static final Identifier PAGE_ID=Identifier.parse("realistic_worldgen:field_page");
    public static final Item PAGE=new Item(new Item.Properties().setId(ResourceKey.create(Registries.ITEM,PAGE_ID)).stacksTo(16));

    public static final Block BLOCK=new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.CARTOGRAPHY_TABLE)
            .setId(ResourceKey.create(Registries.BLOCK,TABLE_ID))) {
        private InteractionResult open(Player player,BlockPos pos) {
            if(player instanceof ServerPlayer server&&!server.isSpectator()) {
                var access=ContainerLevelAccess.create(server.level(),pos.immutable());
                server.openMenu(new SimpleMenuProvider((id,inventory,user)->new NaturalistMenu(id,inventory,access),
                        Component.translatable(getDescriptionId())));
            }
            return InteractionResult.SUCCESS;
        }
        @Override protected InteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,
                                                        Player player,InteractionHand hand,BlockHitResult hit) {
            return open(player,pos);
        }
        @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,
                                                             Player player,BlockHitResult hit) {
            return open(player,pos);
        }
    };

    public static void register() {
        Registry.register(BuiltInRegistries.BLOCK,TABLE_ID,BLOCK);
        var item=new BlockItem(BLOCK,new Item.Properties().setId(ResourceKey.create(Registries.ITEM,TABLE_ID))
                .useBlockDescriptionPrefix());
        Registry.register(BuiltInRegistries.ITEM,TABLE_ID,item);
        item.registerBlocks(Item.BY_BLOCK,item);
        Registry.register(BuiltInRegistries.ITEM,PAGE_ID,PAGE);
        Registry.register(BuiltInRegistries.MENU,TABLE_ID,NaturalistMenu.TYPE);
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(tab->tab.accept(BLOCK));
        // Keep invalid blank pages out of creative searches.
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(tab->tab.accept(page("barn_owl")));
    }

    private static final class Catalog {
        static final List<String> KEYS=List.copyOf(WildlifeMorphs.forms().keySet());
    }

    public static ItemStack randomPage(RandomSource random) {
        var keys=Catalog.KEYS;
        return page(keys.get(random.nextInt(keys.size())));
    }

    public static ItemStack page(String species) {
        if(!WildlifeMorphs.forms().containsKey(species))return ItemStack.EMPTY;
        var page=new ItemStack(PAGE);
        CustomData.update(DataComponents.CUSTOM_DATA,page,tag->tag.putString(SPECIES,species));
        page.set(DataComponents.ITEM_NAME,Component.translatable("item.realistic_worldgen.field_page.named",
                FaunaMinecraftia.animalName(species)));
        return page;
    }

    private static CompoundTag data(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
    }

    public static String species(ItemStack page) {
        if(!page.is(PAGE))return "";
        var key=data(page).getStringOr(SPECIES,"");
        return WildlifeMorphs.forms().containsKey(key)?key:"";
    }

    static boolean isBook(ItemStack stack) {return stack.getItem() instanceof FaunaMinecraftia;}

    public static Set<String> pages(ItemStack book) {
        if(!isBook(book))return Set.of();
        var tags=data(book).getCompoundOrEmpty(PAGES);
        return tags.keySet().stream().filter(key->WildlifeMorphs.forms().containsKey(key)&&tags.getBooleanOr(key,false))
                .collect(Collectors.toUnmodifiableSet());
    }

    public static String latest(ItemStack book) {
        if(!isBook(book))return "";
        var tag=data(book);
        String key=tag.getStringOr(LAST,"");
        return WildlifeMorphs.forms().containsKey(key)&&tag.getCompoundOrEmpty(PAGES).getBooleanOr(key,false)?key:"";
    }

    /** Produce an independent preview. Inputs remain untouched until the result slot is taken. */
    static ItemStack bind(ItemStack book,ItemStack leaf) {
        if(!isBook(book)||book.getCount()!=1)return ItemStack.EMPTY;
        String species=species(leaf);
        if(species.isEmpty()||data(book).getCompoundOrEmpty(PAGES).getBooleanOr(species,false))return ItemStack.EMPTY;
        var result=book.copy();
        CustomData.update(DataComponents.CUSTOM_DATA,result,tag->{
            var pages=tag.getCompoundOrEmpty(PAGES);
            pages.putBoolean(species,true);
            tag.put(PAGES,pages);
            tag.putString(LAST,species);
        });
        return result;
    }
}
