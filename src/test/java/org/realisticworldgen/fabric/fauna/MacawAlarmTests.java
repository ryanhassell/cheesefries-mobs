package org.realisticworldgen.fabric.fauna;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MacawAlarmTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void walkingAndSneakingKeepTheirExactOpenBoundaries() {
        assertTrue(MacawFlock.startles(Math.nextDown(49.0),false));
        assertFalse(MacawFlock.startles(49,false));
        assertTrue(MacawFlock.startles(Math.nextDown(6.0),true));
        assertFalse(MacawFlock.startles(6,true));
    }

    @Test void quietObserverAndWalkerUseTheirOwnDistances() {
        assertFalse(MacawFlock.startles(3*3,true));
        assertTrue(MacawFlock.startles(5*5,false));
        assertFalse(MacawFlock.startles(5*5,true));
    }
}
