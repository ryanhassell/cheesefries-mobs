package org.realisticworldgen.fabric;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DuckFlushSoundTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void oneAlarmCanReachTheRaftAcrossTwoTicks() {
        for(int split=1;split<=6;split++) {
            int starts=0;
            for(int i=0;i<6;i++) {
                double distance=i*1.1;
                if(!Duck.sharesFlush(starts>0,i<split?0:1,distance*distance))starts++;
            }
            assertEquals(1,starts);
        }
    }

    @Test void silentLeadersAndDistantTakeoffsCannotMuteAnotherDuck() {
        assertFalse(Duck.sharesFlush(false,0,0));
        assertTrue(Duck.sharesFlush(true,1,36));
        assertFalse(Duck.sharesFlush(true,0,36.01));
    }

    @Test void followingTheSameRouteDoesNotMuteLaterDepartures() {
        assertFalse(Duck.sharesFlush(true,2,1));
        assertFalse(Duck.sharesFlush(true,59,1));
        assertFalse(Duck.sharesFlush(true,-1,1));
    }
}
