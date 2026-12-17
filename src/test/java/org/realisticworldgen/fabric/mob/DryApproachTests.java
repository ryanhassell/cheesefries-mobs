package org.realisticworldgen.fabric.mob;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DryApproachTests {
    @Test void separatesAnIsolatedPuddleFromAnUnfordableChannel() {
        assertTrue(DryApproach.passable(0,0,96,0,(x,z)->x==32));
        assertFalse(DryApproach.passable(0,0,96,0,(x,z)->x>=32&&x<=44));
        assertFalse(DryApproach.passable(-7,-100,-7,-20,(x,z)->z>=-72&&z<=-64));
    }
    @Test void checksDiagonalsAndStopsAtAnObstruction() {
        assertFalse(DryApproach.passable(0,0,-42,-42,(x,z)->{
            assertEquals(x,z);
            assertTrue(x>=-16);
            return x<=-10;
        }));
        assertTrue(DryApproach.passable(0,0,0,0,(x,z)->fail("Already there")));
    }
}
