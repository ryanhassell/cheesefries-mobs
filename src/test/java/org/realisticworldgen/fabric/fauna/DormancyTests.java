package org.realisticworldgen.fabric.fauna;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** SF2-6 Dormancy: the pure week-temperature gate for a stock and for going home. */
final class DormancyTests {
    @Test void activeAtAndAboveTheThresholdAndNotBelow() {
        assertTrue(Dormancy.active(5.0, 5.0));
        assertTrue(Dormancy.active(12.0, 5.0));
        assertFalse(Dormancy.active(4.99, 5.0));
        assertFalse(Dormancy.active(-20, 5.0));
        assertTrue(Dormancy.active(-3, -5.0));
    }

    @Test void anAnimalGoesHomeOnlyBelowTheDeadBand() {
        assertFalse(Dormancy.goHome(5.0, 5.0));
        assertFalse(Dormancy.goHome(4.0, 5.0), "inside the dead band an animal that is out stays out");
        assertFalse(Dormancy.goHome(3.0, 5.0), "exactly from - band is still out");
        assertTrue(Dormancy.goHome(2.99, 5.0));
        assertTrue(Dormancy.goHome(-10, 5.0));
    }

    @Test void theDeadBandMeansNoFlapping() {
        // sweep a week temperature through the band: a new animal does not appear and none is sent home inside it
        for (double t = 3.0; t < 5.0; t += .1) {
            assertFalse(Dormancy.active(t, 5.0), "no new stock at " + t);
            assertFalse(Dormancy.goHome(t, 5.0), "none sent home at " + t);
        }
    }

    @Test void aMissingWeekTemperatureDoesNothing() {
        assertFalse(Dormancy.active(Double.NaN, 5.0));
        assertFalse(Dormancy.goHome(Double.NaN, 5.0));
    }
}
