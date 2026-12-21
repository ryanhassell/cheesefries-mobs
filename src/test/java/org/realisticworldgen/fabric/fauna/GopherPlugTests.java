package org.realisticworldgen.fabric.fauna;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.PocketGopher.*;

class GopherPlugTests {
    @Test void takesOnlyTheLastPartialPushAndFirstPartOfRetreat() {
        assertEquals(120,RAKE);
        assertEquals(130,PRESS);
        int frames=0,contacts=0;
        float previous=0;
        for(int age=0;age<=LIFE_TICKS;age++) {
            float progress=ClosingStroke.phase(age,false);
            if(progress>0) {
                assertTrue(progress>previous&&progress<1);
                assertTrue(age>RAKE&&age<140);
                previous=progress;
                frames++;
            }
            if(progress==.5F) {
                assertEquals(LIFE_TICKS-RETREAT_TICKS,age);
                contacts++;
            }
        }
        assertEquals(19,frames);
        assertEquals(1,contacts);
    }

    @Test void everyPossibleScareCancelsEvenAfterThePress() {
        for(int age=0;age<=LIFE_TICKS;age++) {
            assertEquals(0F,ClosingStroke.phase(age,true));
        }
        assertTrue(ClosingStroke.phase(PRESS+2,false)>0);
    }
}
