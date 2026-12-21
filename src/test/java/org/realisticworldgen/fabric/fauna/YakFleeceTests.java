package org.realisticworldgen.fabric.fauna;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.realisticworldgen.fabric.fauna.Yak.Fleece.*;

class YakFleeceTests {
    @Test void hayCannotSkipTheDayAfterShearing() {
        for(int bites=0;bites<=6;bites++) {
            assertEquals(GROWING,stage(50000,49999,bites));
            assertEquals(GROWING,stage(50000,73999,bites));
        }
    }

    @Test void onlyMissingGrazingNeedsABale() {
        for(int bites=0;bites<6;bites++) {
            assertEquals(NEEDS_HAY,stage(50000,74000,bites));
            assertEquals(NEEDS_HAY,stage(50000,98000,bites));
        }
        assertEquals(READY,stage(50000,74000,6));
        assertEquals(READY,stage(50000,98000,7));
    }
}
