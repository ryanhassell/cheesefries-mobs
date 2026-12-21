package org.realisticworldgen.fabric;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BeaverWatchTests {
    @Test void onlyLocalUnrestrainedSwimmers() {
        assertTrue(BeaverWatch.encounter(25,true,true));
        assertFalse(BeaverWatch.encounter(25.01,true,true));
        assertFalse(BeaverWatch.encounter(1,false,true));
        assertFalse(BeaverWatch.encounter(1,true,false));
    }

    @Test void eachBeaverGetsOneLookPerHalfSecond() {
        for(int id=-12;id<17;id++) {
            int looks=0;
            for(int t=0;t<200;t++) if(BeaverWatch.due(t,id)) looks++;
            assertEquals(20,looks);
        }
    }

    @Test void oneStrokePerEncounterEvenAfterColonyAlarmWearsOff() {
        var first=new BeaverWatch();
        var other=new BeaverWatch();
        assertTrue(first.seen(true));
        other.heard();
        for(int i=0;i<100;i++) {
            assertFalse(first.seen(true));
            assertFalse(other.seen(true));
        }
        for(int i=0;i<3;i++) assertFalse(first.seen(false));
        assertFalse(first.seen(true),"brief occlusion");
        for(int i=0;i<4;i++) assertFalse(first.seen(false));
        assertTrue(first.seen(true),"new visitor");
    }
}
