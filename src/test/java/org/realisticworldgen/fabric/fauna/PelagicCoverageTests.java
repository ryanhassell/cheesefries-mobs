package org.realisticworldgen.fabric.fauna;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PelagicCoverageTests {
    @Test void onlyCurrentNegativeAnswersAreSkipped() {
        var near=new DomainCache.Near();
        near.begin(-17,42,37);
        assertFalse(near.excluded(81));
        assertFalse(near.holds(81,()->false));
        assertTrue(near.excluded(81));
        assertTrue(near.holds(80,()->true));
        assertFalse(near.excluded(80));
        assertFalse(near.begin(-18,43,38));
        assertTrue(near.excluded(81));
        assertTrue(near.begin(-16,43,39));
        assertFalse(near.excluded(81));
        assertFalse(near.holds(81,()->false));
        assertTrue(near.begin(-16,43,1239));
        assertFalse(near.excluded(81));
    }
}
