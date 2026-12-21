package org.realisticworldgen.fabric.fauna;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LemurAlarmTests {
    @Test void theSignalEndsOnceAndRepeatedWarningsDoNotExtendThePause() {
        var alarm=new RingTailedLemur.Alarm();
        assertFalse(alarm.tick());
        for(int cycle=0;cycle<2;cycle++) {
            assertTrue(alarm.begin());
            for(int tick=1;tick<=120;tick++) {
                assertTrue(alarm.active());
                assertFalse(alarm.begin());
                assertEquals(tick==40,alarm.tick());
            }
            assertFalse(alarm.active());
            assertFalse(alarm.tick());
        }
    }
}
