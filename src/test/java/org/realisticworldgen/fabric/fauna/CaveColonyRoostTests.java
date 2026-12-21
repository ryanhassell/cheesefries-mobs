package org.realisticworldgen.fabric.fauna;

import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CaveColonyRoostTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void onlyTheBatsHearASprintBeyondTheirLightRadius() {
        assertTrue(CaveColony.startles(true,64,true,false));
        assertFalse(CaveColony.startles(true,64.01,true,false));
        assertFalse(CaveColony.startles(true,1,false,false));
        assertTrue(CaveColony.startles(true,36,false,true));
        assertFalse(CaveColony.startles(true,36.01,false,true));
        assertFalse(CaveColony.startles(false,1,true,false));
        assertTrue(CaveColony.startles(false,64,false,true));
        assertFalse(CaveColony.startles(false,64.01,true,true));
    }

    @Test void oneDurationPerBatFlushEvenUnderRepeatedDisturbance() {
        var random=RandomSource.create(847L);
        var control=RandomSource.create(847L);
        for(int i=0;i<256;i++) {
            int ticks=CaveColony.alarmTicks(true,0,random);
            assertTrue(ticks>=200&&ticks<=400);
            assertEquals(200+control.nextInt(201),ticks);
            assertEquals(ticks-40,CaveColony.alarmTicks(true,ticks-40,random));
            assertEquals(80,CaveColony.alarmTicks(true,1,random));
            assertEquals(80,CaveColony.alarmTicks(false,0,random));
        }
    }
}
