package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RobinSoilProbeTests {
    private static final BlockPos SITE=new BlockPos(15,65,-1);

    @Test void oneShallowThenFullPairPerBoutWithOnlyTwoSiteChecks() {
        var probe=new Robin.SoilProbe();
        int[] checks={0};
        java.util.function.Predicate<BlockPos> damp=p->{checks[0]++;return true;};
        assertFalse(probe.stroke(8,SITE,false,damp));
        assertEquals(0,checks[0]);
        assertTrue(probe.stroke(18,SITE,false,damp));
        assertEquals(.65F,probe.depth(4,14));
        assertEquals(0F,probe.depth(0,10));
        assertTrue(probe.stroke(8,SITE,false,damp));
        assertEquals(1F,probe.depth(4,4));
        assertEquals(0F,probe.depth(0,0));
        probe.beginStop();
        assertFalse(probe.stroke(18,SITE,false,damp));
        assertTrue(probe.stroke(8,SITE,true,damp));
        assertEquals(2,checks[0]);
        probe.reset();
        assertTrue(probe.stroke(18,SITE,false,damp));
    }

    @Test void dryGroundKeepsOrdinaryRollAndAnInterruptedPairCannotRestart() {
        var probe=new Robin.SoilProbe();
        assertFalse(probe.stroke(18,SITE,false,p->false));
        assertTrue(probe.stroke(8,SITE,true,p->fail("dry stop")));
        probe.beginStop();
        assertTrue(probe.stroke(18,SITE,false,p->true));
        assertFalse(probe.stroke(8,SITE,true,p->false));
        assertFalse(probe.active());
        probe.reset();
        assertTrue(probe.stroke(18,SITE,false,p->true));
        assertFalse(probe.stroke(8,SITE.east(),true,p->fail("must not inspect the next chunk")));
        assertFalse(probe.active());
        probe.reset();
        assertTrue(probe.stroke(18,SITE,false,p->true));
        probe.interrupt();
        assertFalse(probe.stroke(8,SITE,true,p->fail("interrupted")));
    }
}
