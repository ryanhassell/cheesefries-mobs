package org.realisticworldgen.fabric.mob;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MoundSearchClockTests {
    @Test void alternateGoalChecksStillSearchEvery120Ticks() {
        var clock=new MoundSearchClock();
        for(int t=1;t<=481;t+=2) {
            assertEquals((t-1)%120==0,clock.due(t),"tick "+t);
            if(clock.due(t)) clock.started(t);
        }
    }

    @Test void aSuspendedGoalDoesNotWaitAgainOrCatchUpInBursts() {
        var clock=new MoundSearchClock();
        clock.started(50);
        assertTrue(clock.due(755));
        clock.started(755);
        assertFalse(clock.due(755));
        assertFalse(clock.due(874));
        assertTrue(clock.due(875));
    }

    @Test void aColdTileRetriesOnceAfterTwentyTicks() {
        var clock=new MoundSearchClock();
        clock.started(21);
        clock.pending();
        assertFalse(clock.due(40));
        assertTrue(clock.due(41));
        clock.started(41);
        assertFalse(clock.due(61));
        assertTrue(clock.due(161));
    }

    @Test void elapsedTicksSurviveAnIntegerWrap() {
        var clock=new MoundSearchClock();
        int t=Integer.MAX_VALUE-10;
        clock.started(t);
        assertFalse(clock.due(t+119));
        assertTrue(clock.due(t+120));
    }
}
