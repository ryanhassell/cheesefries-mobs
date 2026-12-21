package org.realisticworldgen.fabric.fauna;

import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.PerchBird.Act;

import static org.junit.jupiter.api.Assertions.*;

class CanyonWrenRainTests {
    @Test void anExposedLedgeGetsOnePreenUntilTheSoloCanResume() {
        var pause=new CanyonWren.RainPause();
        assertEquals(Act.SING,pause.choose(true,false));
        assertEquals(Act.PREEN,pause.choose(true,true));
        for(int attempt=0;attempt<100;attempt++) assertEquals(Act.NONE,pause.choose(true,true));
        assertEquals(Act.SING,pause.choose(true,false),"shelter or clearing weather");
        assertEquals(Act.PREEN,pause.choose(true,true),"the next solo is independent");
    }

    @Test void clingingNeverSpendsTheLedgePreenAndADryWallCanStillSing() {
        var pause=new CanyonWren.RainPause();
        assertEquals(Act.NONE,pause.choose(false,true));
        assertEquals(Act.PREEN,pause.choose(true,true));
        assertEquals(Act.NONE,pause.choose(false,true));
        assertEquals(Act.NONE,pause.choose(true,true));
        assertEquals(Act.SING,pause.choose(false,false));
        assertEquals(Act.SING,pause.choose(false,false));
    }

    @Test void rainDoesNotSynchronizeChecksOrRestartDuringTheFortyTickPreen() {
        var random=RandomSource.create(847);
        int earliest=Integer.MAX_VALUE,latest=0;
        for(int i=0;i<1000;i++) {
            int delay=CanyonWren.RainPause.retry(random);
            assertTrue(delay>Act.PREEN.ticks);
            earliest=Math.min(earliest,delay);
            latest=Math.max(latest,delay);
        }
        assertEquals(100,earliest);
        assertEquals(200,latest);
    }
}
