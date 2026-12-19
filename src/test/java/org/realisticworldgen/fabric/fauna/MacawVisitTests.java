package org.realisticworldgen.fabric.fauna;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MacawVisitTests {
    @Test void theLickWindowEndsBeforeNoonAndRestartsAtDaybreak() {
        assertTrue(MacawFlock.morning(0));
        assertTrue(MacawFlock.morning(3499));
        assertFalse(MacawFlock.morning(3500));
        assertFalse(MacawFlock.morning(6000));
        assertFalse(MacawFlock.morning(23999));
        assertTrue(MacawFlock.morning(24000));
        assertFalse(MacawFlock.morning(-1));
    }
    @Test void aMissingBankDoesNotOfferASeat() {
        assertFalse(MacawSites.holds(null,null));
    }
}
