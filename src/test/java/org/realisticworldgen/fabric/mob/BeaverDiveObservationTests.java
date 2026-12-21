package org.realisticworldgen.fabric.mob;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BeaverDiveObservationTests {
    @Test void requiresActualDescentDuringTheSameDive() {
        assertTrue(HomeGoal.completedDive(1,1,.075));
        assertTrue(HomeGoal.completedDive(10,10,.75));
        assertFalse(HomeGoal.completedDive(0,0,.5));
        assertFalse(HomeGoal.completedDive(9,9,0));
        assertFalse(HomeGoal.completedDive(4,4,-.3));
        assertFalse(HomeGoal.completedDive(10,12,.75));
    }
}
