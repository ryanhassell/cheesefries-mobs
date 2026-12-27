package org.realisticworldgen.fabric.fauna;

import net.minecraft.resources.Identifier;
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

    @Test void onlyExposedPlainGravelQualifiesForAPair() {
        for(String bed:new String[]{"minecraft:gravel","realistic_worldgen:limestone_gravel","realistic_worldgen:tuff_gravel"})
            assertTrue(Dipper.shallowGravel(Identifier.parse(bed),1));
        for(String bed:new String[]{"minecraft:stone","minecraft:sand","minecraft:suspicious_gravel",
                "realistic_worldgen:gilded_gravel","realistic_worldgen:diamond_gravel","realistic_worldgen:black_sand",
                "other:granite_gravel","realistic_worldgen:unknown_gravel"})
            assertFalse(Dipper.shallowGravel(Identifier.parse(bed),2));
    }

    @Test void twoCompleteDipsMustFitWithTimeToRaiseTheHead() {
        var gravel=Identifier.parse("minecraft:gravel");
        assertFalse(Dipper.shallowGravel(gravel,0));
        assertTrue(Dipper.shallowGravel(gravel,2));
        assertFalse(Dipper.shallowGravel(gravel,3));
        int pair=2*Dipper.PROBE_TICKS+4;
        assertTrue(pair<DipperForage.WALK_LEAST);
        assertTrue(Dipper.timeForPair(pair));
        assertFalse(Dipper.timeForPair(pair-1));
        assertFalse(Dipper.timeForPair(Dipper.PROBE_TICKS));
    }
}
