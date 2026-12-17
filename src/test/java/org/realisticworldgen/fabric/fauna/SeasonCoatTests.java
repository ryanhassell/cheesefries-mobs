package org.realisticworldgen.fabric.fauna;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.planet.season.RabbitCoatRule;
import org.realisticworldgen.planet.season.SeasonCoat;
import org.realisticworldgen.planet.season.SeasonCoat.Coat;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** SF2-6 SeasonCoat: the rabbit's window with a MOULT band of JITTER either side of each edge. */
final class SeasonCoatTests {
    private static final double COLD = -12, WARM = 6;
    private static final double J = RabbitCoatRule.JITTER;

    @Test void winterInsideTheRabbitWindowClearOfTheEdges() {
        for (double p : new double[] {.75, .80, .90, .99, 0, .03, .07}) {
            assertEquals(Coat.WINTER, SeasonCoat.coatAt(p, COLD, 0), "phase " + p);
            // and it is inside the very window the rabbit uses
            assertTrue(RabbitCoatRule.inWindow(p, 0));
        }
    }

    @Test void moultWithinJitterOfEachEdge() {
        for (double d : new double[] {-J + .005, -.02, 0, .02, J - .005}) {
            assertEquals(Coat.MOULT, SeasonCoat.coatAt(RabbitCoatRule.WHITE_FROM + d, COLD, 0), "start edge " + d);
            assertEquals(Coat.MOULT, SeasonCoat.coatAt(RabbitCoatRule.WHITE_UNTIL + d, COLD, 0), "end edge " + d);
        }
        // just outside the band: not moult
        assertEquals(Coat.SUMMER, SeasonCoat.coatAt(RabbitCoatRule.WHITE_FROM - J - .005, COLD, 0));
        assertEquals(Coat.WINTER, SeasonCoat.coatAt(RabbitCoatRule.WHITE_FROM + J + .005, COLD, 0));
        assertEquals(Coat.WINTER, SeasonCoat.coatAt(RabbitCoatRule.WHITE_UNTIL - J - .005, COLD, 0));
        assertEquals(Coat.SUMMER, SeasonCoat.coatAt(RabbitCoatRule.WHITE_UNTIL + J + .005, COLD, 0));
    }

    @Test void summerOutsideTheWindow() {
        for (double p : new double[] {.2, .3, .45, .6}) assertEquals(Coat.SUMMER, SeasonCoat.coatAt(p, COLD, 0), "phase " + p);
    }

    @Test void aWarmCellKeepsSummerAllYear() {
        for (int i = 0; i < 1000; i++) assertEquals(Coat.SUMMER, SeasonCoat.coatAt(i / 1000.0, WARM, 0), "phase " + i / 1000.0);
        assertEquals(Coat.SUMMER, SeasonCoat.coatAt(.9, 0.0, 0), "exactly 0 C is not snow country, as for the rabbit");
        assertEquals(Coat.WINTER, SeasonCoat.coatAt(.9, -.01, 0));
    }

    @Test void theBandFollowsTheBirdsOwnShiftSoAFlockDoesNotChangeOnOneTick() {
        // an unshifted bird is mid-winter at .80; a bird shifted +.04 has its start edge at .74: it is moulting at .75
        assertEquals(Coat.WINTER, SeasonCoat.coatAt(.80, COLD, 0));
        assertEquals(Coat.MOULT, SeasonCoat.coatAt(.75, COLD, J));
        assertEquals(Coat.WINTER, SeasonCoat.coatAt(.75, COLD, 0));
        Random random = new Random(26);
        int distinct = 0;
        for (int i = 0; i < 200; i++) {
            if (SeasonCoat.coatFor(.72, COLD, random.nextLong()) != SeasonCoat.coatFor(.72, COLD, random.nextLong())) distinct++;
        }
        assertTrue(distinct > 5, "birds of one flock are not all in the same coat at one phase: " + distinct);
    }

    @Test void theRabbitWindowIsBitForBitUnchanged() {
        for (int i = 0; i < 2000; i++) {
            double p = i / 2000.0, o = (i % 9 - 4) * .01;
            double q = p - o;
            q -= Math.floor(q);
            assertEquals(q >= .70 || q < .12, RabbitCoatRule.inWindow(p, o), "phase " + p + " shift " + o);
        }
    }

    @Test void theThreeCoatsAreInTheOrderOfTheSkinByte() {
        assertEquals(0, Coat.SUMMER.ordinal());
        assertEquals(1, Coat.MOULT.ordinal());
        assertEquals(2, Coat.WINTER.ordinal());
    }
}
