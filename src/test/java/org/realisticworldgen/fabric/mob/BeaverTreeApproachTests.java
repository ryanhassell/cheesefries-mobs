package org.realisticworldgen.fabric.mob;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.mob.GnawTreeGoal.Approach.*;

class BeaverTreeApproachTests {
    @Test void noRouteTriesOncePerSecondThenFindsAnotherTree() {
        int attempts=0;
        for(int tick=0;tick<400;tick++) {
            var step=GnawTreeGoal.approach(false,tick,0);
            assertEquals(tick%20==0?PATH:WAIT,step);
            if(step==PATH) attempts++;
        }
        assertEquals(20,attempts);
        assertEquals(OTHER_TREE,GnawTreeGoal.approach(false,400,0));
    }

    @Test void anInterruptedStumpIsRememberedForLater() {
        for(int done=1;done<GnawTreeGoal.PASSES;done++) {
            assertEquals(PAUSE,GnawTreeGoal.approach(false,400,done));
            assertEquals(PATH,GnawTreeGoal.approach(false,0,done));
        }
    }

    @Test void kitNavigationStaysUnchanged() {
        assertEquals(PATH,GnawTreeGoal.approach(true,19,0));
        assertEquals(PATH,GnawTreeGoal.approach(true,401,0));
    }
}
