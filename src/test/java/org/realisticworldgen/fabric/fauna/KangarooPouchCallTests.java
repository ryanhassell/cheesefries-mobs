package org.realisticworldgen.fabric.fauna;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.Kangaroo.*;

class KangarooPouchCallTests {
    @org.junit.jupiter.api.BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void anAnswerBelongsToTheSameRideAndAlarmClock() {
        for(int i=0;i<=9;i++)assertTrue(sameRide(i,i,17,17));
        assertFalse(sameRide(9,9,17,18));
        assertFalse(sameRide(9,9,-1,-1));
        assertFalse(sameRide(9,8,17,17));
        assertFalse(sameRide(-1,-1,17,17));
        assertFalse(sameRide(10,10,17,17));
    }

    @Test void theNodSettlesAsTheJoeyReplies() {
        assertEquals(0,pouchPulse(-1));
        assertEquals(1,pouchPulse(4));
        assertEquals(1,pouchPulse(8));
        assertTrue(pouchPulse(9)>0&&pouchPulse(9)<1);
        assertEquals(0,pouchPulse(14));
        for(int i=1;i<=60;i++) {
            float t=i/4F;
            assertTrue(Math.abs(pouchPulse(t)-pouchPulse(t-.25F))<=.063F);
        }
    }
}
