package org.realisticworldgen.fabric.fauna;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class KomodoScentTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void outsideDefensiveReachAndWithinOneShortLook() {
        assertFalse(Komodo.scentRange(0,0,3.99,0));
        assertTrue(Komodo.scentRange(0,0,4,0));
        assertTrue(Komodo.scentRange(0,0,12,0));
        assertFalse(Komodo.scentRange(0,0,12.01,0));
        assertTrue(Komodo.scentRange(0,2.5,7,0));
        assertFalse(Komodo.scentRange(0,-2.51,7,0));
        assertFalse(Komodo.scentRange(0,1,12,0));
        assertFalse(Komodo.scentRange(0,Double.NaN,7,0));
    }

    @Test void frontArcTurnsWithTheDragon() {
        for(int yaw=-360;yaw<=360;yaw+=15) {
            for(int offset:new int[]{-180,-46,-44,0,44,46,180}) {
                double theta=Math.toRadians(yaw+offset);
                assertEquals(Math.abs(offset)<45,Komodo.scentRange(-7*Math.sin(theta),0,7*Math.cos(theta),yaw));
            }
        }
    }
}
