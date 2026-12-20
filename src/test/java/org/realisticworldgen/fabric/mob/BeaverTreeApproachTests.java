package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import org.realisticworldgen.fabric.BeaverWorks;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.mob.GnawTreeGoal.Approach.*;

class BeaverTreeApproachTests {
    @Test void aBlockedHaulPausesAfterTwentyPathRequestsAndLeavesKitsAlone() {
        int attempts=0;
        for(int tick=0;tick<400;tick++) {
            var step=WorksGoal.approach(false,tick);
            if(step==WorksGoal.Walk.PATH) attempts++;
            assertEquals(tick%20==0?WorksGoal.Walk.PATH:WorksGoal.Walk.WAIT,step);
        }
        assertEquals(20,attempts);
        assertEquals(WorksGoal.Walk.REST,WorksGoal.approach(false,400));
        assertEquals(WorksGoal.Walk.PATH,WorksGoal.approach(true,401));
    }

    @Test void aSecondBuilderKeepsItsLoadUntilItReachesTheNewGap() {
        var builder=new WorksGoal.Works() {
            boolean loaded=true;
            int delivered,placed;
            public boolean carrying() {return loaded;}
            public void carry(boolean value) {loaded=value;}
            public void delivered() {delivered++;}
            public BeaverWorks.Site site() {return null;}
            public void keepSite(BeaverWorks.Site site) {}
            public BlockPos felling() {return null;}
            public void keepFelling(BlockPos pos) {}
            public BlockPos lodge() {return null;}
            public void keepLodge(BlockPos pos) {}
            public int crest() {return 0;}
        };
        var first=BlockPos.ZERO;
        var second=first.east(6);
        Runnable place=()->builder.placed++;
        assertFalse(WorksGoal.finishDelivery(builder,first,second,place));
        assertFalse(WorksGoal.finishDelivery(builder,first,null,place));
        assertTrue(builder.carrying());
        assertEquals(0,builder.placed+builder.delivered);
        assertTrue(WorksGoal.finishDelivery(builder,second,second,place));
        assertFalse(builder.carrying());
        assertFalse(WorksGoal.finishDelivery(builder,second,second,place));
        assertEquals(1,builder.placed);
        assertEquals(1,builder.delivered);
    }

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
