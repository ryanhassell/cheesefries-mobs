package org.realisticworldgen.fabric.fauna;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HornedLizardTrailTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void normalHideAndEmergenceStayUnchanged() {
        for(int tick=0;tick<=152;tick++) {
            int expected=Math.min(24,Math.min(tick,(152-tick)*2));
            assertEquals(expected,HornedLizard.sandDepth(tick,false));
            if(tick<=40||tick>=120)assertEquals(expected,HornedLizard.sandDepth(tick,true));
        }
    }

    @Test void twoGradualPeeksKeepTheLizardPartlyConcealed() {
        int peeks=0,previous=24;
        for(int tick=24;tick<=140;tick++) {
            int depth=HornedLizard.sandDepth(tick,true);
            assertTrue(depth>=6&&depth<=24);
            assertTrue(Math.abs(depth-previous)<=2);
            if(depth<24&&previous==24)peeks++;
            previous=depth;
        }
        assertEquals(2,peeks);
        for(int at:new int[]{54,106}) {
            assertEquals(6,HornedLizard.sandDepth(at,true));
            assertEquals(24,HornedLizard.sandDepth(at,false));
        }
    }
}
