package org.realisticworldgen.fabric.fauna;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.bird.Soar;

import static org.junit.jupiter.api.Assertions.*;

class CondorSunTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void onlyTheMorningWindowIncludingClockWrap() {
        for(long day:new long[]{-24000L,0L,48000L}) {
            assertFalse(Condor.morning(day+999));
            assertTrue(Condor.morning(day+1000));
            assertTrue(Condor.morning(day+4999));
            assertFalse(Condor.morning(day+5000));
            assertFalse(Condor.morning(day+12000));
            assertFalse(Condor.morning(day+23500));
        }
    }

    @Test void theWingDisplayFitsBeforeThermalsBegin() {
        for(int i=1000;i<1000+PerchBird.Act.STRETCH.ticks;i++) {
            assertTrue(Condor.morning(i));
            assertFalse(Condor.night(i));
            assertTrue(Soar.sun(i)<.15);
        }
    }
}
