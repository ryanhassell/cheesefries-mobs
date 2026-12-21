package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.WildlifePages;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class WildlifeDiscoveriesTests {
    @Test void aNewObservationChangesOnlyItsOwnFormAndConnection() {
        var old=new WildlifePages.Row("beaver.base",true,"",0,0);
        var hidden=new WildlifePages.Row("beaver.shiny",false,"",0,0);
        var join=new WildlifePages(true,List.of(hidden,old));
        var initial=WildlifeDiscoveries.update(List.of(),join);
        var found=new WildlifePages.Row("beaver.shiny",true,"minecraft:overworld",-52,21);
        var next=WildlifeDiscoveries.update(initial,new WildlifePages(false,List.of(found)));
        assertEquals(2,next.size());
        assertEquals(initial.getFirst(),next.getFirst());
        assertEquals("base",initial.getFirst().form());
        assertEquals("shiny",next.getLast().form());
        assertTrue(next.getLast().seen());
        assertEquals(-52,next.getLast().x());
        assertFalse(initial.getLast().seen());
        assertThrows(UnsupportedOperationException.class,next::clear);
        assertEquals(initial,WildlifeDiscoveries.update(next,join));
        assertTrue(WildlifeDiscoveries.update(next,new WildlifePages(true,List.of())).isEmpty());
    }
}
