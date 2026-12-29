package org.realisticworldgen.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.client.StringSplitter;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.TooltipDisplay;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.WildlifeDiscoveries.Entry;
import org.realisticworldgen.fabric.fauna.FaunaNotes;
import org.realisticworldgen.fabric.fauna.WildlifeMorphs;

import static org.junit.jupiter.api.Assertions.*;

class FieldPageComparisonTests {
    @BeforeAll static void boot() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void borrowedBooksAndDifferentReadersExposeOnlyTheBasicHabitat() {
        var borrowed=Set.of("sable");
        var fresh=Set.of("barn_owl");
        var unseen=new Entry("sable","base",false,"",0,0);
        var other=new Entry("barn_owl","base",true,"minecraft:overworld",111,222);
        var reader=List.of(unseen,other);
        var sighted=new Entry("sable","shiny",true,"minecraft:the_nether",-453,928);
        var blank=new FieldPageComparison.Match(false,"");
        assertEquals(blank,FieldPageComparison.compare("sable",fresh,reader));
        var note=FaunaNotes.habitat("sable");
        assertFalse(note.isEmpty());
        assertEquals(new FieldPageComparison.Match(true,note),FieldPageComparison.compare("sable",borrowed,reader));
        assertEquals(new FieldPageComparison.Match(false,note),FieldPageComparison.compare("sable",fresh,List.of(unseen,sighted)));
        assertEquals(blank,FieldPageComparison.compare("sable",fresh,List.of()));
        assertEquals(blank,FieldPageComparison.compare("sable",fresh,reader));
    }

    @Test void visibilityTracksExistingBookAccessForEverySpecies() {
        var splitter=new StringSplitter((point,style)->6f);
        for(var species:WildlifeMorphs.forms().keySet()) {
            var field=FaunaNotes.habitat(species);
            for(boolean seen:new boolean[]{true,false}) for(boolean bound:new boolean[]{true,false}) {
                Set<String> pages=bound?Set.of(species):Set.of();
                var observations=List.of(new Entry(species,"base",seen,"",0,0));
                var index=new FaunaIndex(pages);
                index.refresh(observations,"minecraft:overworld");
                var match=FieldPageComparison.compare(species,pages,observations);
                assertEquals(index.bound(index.animal()),match.bound(),species);
                assertEquals(index.readable(index.animal())?field:"",match.habitat(),species);
                assertEquals(seen?1:0,index.formsFound());
            }
            var lines=new ArrayList<Component>();
            FieldPageComparison.wrap(lines,splitter,Component.literal(field),ChatFormatting.GRAY);
            assertFalse(lines.isEmpty());
            assertTrue(lines.size()<=3,species);
            for(var line:lines) assertTrue(splitter.stringWidth(line)<=FieldPageComparison.WIDTH,species);
            var joined=String.join("",lines.stream().map(Component::getString).toList());
            assertEquals(field.replace(" ",""),joined.replace(" ",""),species);
        }
    }

    @Test void hiddenDataNeverEnablesAPageTooltip() {
        var page=new ItemStack(Holder.direct(Items.PAPER));
        assertTrue(FieldPageComparison.visible(page));
        for(var key:List.of(DataComponents.ITEM_NAME,DataComponents.CUSTOM_DATA)) {
            page.set(DataComponents.TOOLTIP_DISPLAY,TooltipDisplay.DEFAULT.withHidden(key,true));
            assertFalse(FieldPageComparison.visible(page));
        }
        page.set(DataComponents.TOOLTIP_DISPLAY,new TooltipDisplay(false,true,new java.util.LinkedHashSet<>()));
        assertFalse(FieldPageComparison.visible(page));
    }
}
