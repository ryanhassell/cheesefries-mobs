package org.realisticworldgen.fabric.fauna;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GrassMouseForageTests {
    @Test void aMouseNeedsQuietTimeAndRoomForTheWholeMeal() {
        assertFalse(GrassMouseForage.ready(7,60,350,330));
        assertFalse(GrassMouseForage.ready(8,41,350,330));
        assertFalse(GrassMouseForage.ready(8,42,329,330));
        assertTrue(GrassMouseForage.ready(8,42,330,330));
    }

    @Test void seedsAppearOnceBetweenPickupAndSwallow() {
        int starts=0,stops=0;
        boolean held=false;
        for(int i=-4;i<=180;i++) {
            float t=i/4F;
            boolean next=GrassMouseForage.holding(t);
            if(next&&!held) {starts++;assertEquals(13,t);}
            if(!next&&held) {stops++;assertEquals(34,t);}
            held=next;
        }
        assertEquals(1,starts);
        assertEquals(1,stops);
        assertFalse(GrassMouseForage.holding(GrassMouseForage.DIP));
        assertTrue(GrassMouseForage.holding(GrassMouseForage.LIFT));
    }
}
