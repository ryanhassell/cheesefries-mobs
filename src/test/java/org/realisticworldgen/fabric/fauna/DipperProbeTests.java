package org.realisticworldgen.fabric.fauna;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DipperProbeTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void oneShortProbeFitsEvenTheShortestWalk() {
        assertTrue(Dipper.PROBE_TICKS<DipperForage.WALK_LEAST/2);
        assertEquals(0,Dipper.probeDepth(-.5F));
        assertEquals(0,Dipper.probeDepth(Dipper.PROBE_TICKS));
        assertEquals(0,Dipper.probeDepth(30));
        assertEquals(1,Dipper.probeDepth(5));
        assertEquals(1,Dipper.probeDepth(7));
        for(int i=1;i<=4*Dipper.PROBE_TICKS;i++) {
            float t=i/4F;
            float delta=Dipper.probeDepth(t)-Dipper.probeDepth(t-.25F);
            assertTrue(Math.abs(delta)<.076F);
            assertTrue(t<=6?delta>=0:delta<=0);
        }
    }
}
