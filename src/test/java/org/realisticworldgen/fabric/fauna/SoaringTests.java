package org.realisticworldgen.fabric.fauna;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SoaringTests {
    @Test void firstWindSampleAndRefresh() {
        assertTrue(CondorSoarGoal.sampleDue(123,Long.MIN_VALUE));
        assertFalse(CondorSoarGoal.sampleDue(322,123));
        assertTrue(CondorSoarGoal.sampleDue(323,123));
        assertTrue(CondorSoarGoal.sampleDue(0,123));
    }
    @Test void wingbeatsReturnInLightWind() {
        assertTrue(Albatross.Flight.needsStroke(7,4,12));
        assertTrue(Albatross.Flight.needsStroke(7,2,140));
        assertFalse(Albatross.Flight.needsStroke(7,5,140));
        assertTrue(Albatross.Flight.needsStroke(1,5,140));
        assertFalse(Albatross.Flight.needsStroke(1,5,169));
    }
}
