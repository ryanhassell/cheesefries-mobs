package org.realisticworldgen.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.StringSplitter;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.TooltipDisplay;
import org.realisticworldgen.fabric.fauna.FaunaMinecraftia;
import org.realisticworldgen.fabric.fauna.FaunaNotes;
import org.realisticworldgen.fabric.fauna.NaturalistMenu;
import org.realisticworldgen.fabric.fauna.NaturalistTable;

/** Check a loose page before buying or binding. The offer and both books stay untouched. */
final class FieldPageComparison {
    private FieldPageComparison() {}
    private static final String PREFIX="gui.realistic_worldgen.naturalist.";
    static final int WIDTH=138;

    static void register() {
        ItemTooltipCallback.EVENT.register((stack,context,flag,lines)->{
            if(lines.isEmpty()||!stack.is(NaturalistTable.PAGE)||!visible(stack)) return;
            var species=NaturalistTable.species(stack);
            if(species.isEmpty()) return;
            var client=Minecraft.getInstance();
            if(client==null||!client.isSameThread()) return;
            var player=client.player;
            if(player==null||client.level==null) return;

            // Slot 2 is only a preview. A book must actually be in the input or in hand.
            var book=player.containerMenu instanceof NaturalistMenu menu?menu.getSlot(0).getItem():ItemStack.EMPTY;
            var source="table";
            if(!(book.getItem() instanceof FaunaMinecraftia)) {
                book=player.getMainHandItem();
                source="main";
            }
            if(!(book.getItem() instanceof FaunaMinecraftia)) {
                book=player.getOffhandItem();
                source="off";
            }
            var extra=new ArrayList<Component>();
            var splitter=client.font.getSplitter();
            if(book.getItem() instanceof FaunaMinecraftia) {
                if(!visible(book)||book.getCount()!=1) return;
                var match=compare(species,NaturalistTable.pages(book),WildlifeDiscoveries.entries());
                var label=Component.translatable(PREFIX+(match.bound()?"bound_here":"new_here"),Component.translatable(PREFIX+source));
                wrap(extra,splitter,label,match.bound()?ChatFormatting.GREEN:ChatFormatting.GOLD);
                var note=match.habitat().isEmpty()?Component.translatable(PREFIX+"learn"):Component.literal(match.habitat());
                wrap(extra,splitter,note,ChatFormatting.GRAY);
            } else wrap(extra,splitter,Component.translatable(PREFIX+"compare"),ChatFormatting.GRAY);
            lines.addAll(1,extra);
        });
    }

    static boolean visible(ItemStack stack) {
        var display=stack.getOrDefault(DataComponents.TOOLTIP_DISPLAY,TooltipDisplay.DEFAULT);
        return !display.hideTooltip()&&display.shows(DataComponents.CUSTOM_DATA)&&display.shows(DataComponents.ITEM_NAME);
    }

    record Match(boolean bound,String habitat) {}

    /** Same read gate as FaunaIndex. A sighting never means this physical copy has a page. */
    static Match compare(String species,Set<String> pages,List<WildlifeDiscoveries.Entry> entries) {
        boolean bound=pages.contains(species);
        if(bound) return new Match(true,FaunaNotes.habitat(species));
        for(var entry:entries)
            if(entry.seen()&&entry.species().equals(species)) return new Match(false,FaunaNotes.habitat(species));
        return new Match(false,"");
    }

    static void wrap(List<Component> lines,StringSplitter splitter,Component text,ChatFormatting color) {
        var plain=text.getString();
        splitter.splitLines(plain,WIDTH,Style.EMPTY,false,(style,start,end)->
                lines.add(Component.literal(plain.substring(start,end)).withStyle(color)));
    }
}
