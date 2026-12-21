package org.realisticworldgen.fabric;

import net.minecraft.world.entity.EntityEvent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.Penguin.Work.*;
import static org.realisticworldgen.fabric.PenguinDrying.*;

class PenguinDryingTests {
    private final PenguinDrying bird=new PenguinDrying();

    private byte stand(int tick) {
        return bird.tick(tick,STAND,true,true,true,true,false);
    }

    private void land() {
        bird.ashore(0,MIN_SWIM+20,false);
        for(int t=1;t<SETTLE;t++) assertEquals(0,stand(t));
        assertEquals(EntityEvent.SHAKE_WETNESS,stand(SETTLE));
    }

    @Test void oneShakeAfterAnActualSwimAndAQuietLanding() {
        land();
        for(int t=SETTLE+1;t<=SETTLE+LENGTH;t++) assertEquals(0,stand(t));
        assertFalse(bird.pending());
        bird.ashore(SETTLE+REST-1,500,false);
        assertFalse(bird.pending());
        bird.ashore(SETTLE+REST,500,false);
        assertTrue(bird.pending());
    }

    @Test void noChicksSplashesOrLongDelayedBouts() {
        bird.ashore(0,500,true);
        assertFalse(bird.pending());
        bird.ashore(0,MIN_SWIM-1,false);
        assertFalse(bird.pending());
        bird.ashore(0,MIN_SWIM,false);
        for(int t=1;t<=WINDOW;t++) assertEquals(0,bird.tick(t,WALK,true,true,false,true,false));
        assertEquals(0,stand(WINDOW+1));
        assertFalse(bird.pending());
    }

    @Test void aBriefWadeOrAStepRestartsTheDryFootingClock() {
        bird.ashore(0,200,false);
        for(int t=1;t<SETTLE;t++) assertEquals(0,stand(t));
        assertEquals(0,bird.tick(SETTLE,STAND,true,false,true,true,false));
        assertEquals(0,bird.tick(SETTLE+1,WALK,true,true,false,true,false));
        for(int t=SETTLE+2;t<=2*SETTLE;t++) assertEquals(0,stand(t));
        assertEquals(EntityEvent.SHAKE_WETNESS,stand(2*SETTLE+1));
    }

    @Test void walkingDivingHuddlesCallsAndNestWorkCancelImmediately() {
        for(var work:Penguin.Work.values()) {
            if(work==STAND) continue;
            var other=new PenguinDrying();
            other.ashore(0,300,false);
            for(int t=1;t<=SETTLE;t++) other.tick(t,STAND,true,true,true,true,false);
            assertEquals(EntityEvent.CANCEL_SHAKE_WETNESS,
                    other.tick(SETTLE+1,work,true,true,true,true,false),work.name());
            assertFalse(other.pending());
        }
    }

    @Test void slipsWaterMotionDangerChickCareAndTickGapsAllStopExactlyOnce() {
        for(int mode=0;mode<6;mode++) {
            var other=new PenguinDrying();
            other.ashore(0,100,false);
            for(int t=1;t<=SETTLE;t++) other.tick(t,STAND,true,true,true,true,false);
            assertEquals(EntityEvent.CANCEL_SHAKE_WETNESS,other.tick(SETTLE+(mode==5?2:1),STAND,
                    mode!=0,mode!=1,mode!=2,mode!=3,mode==4));
            assertFalse(other.pending());
            assertEquals(0,other.cancel());
        }
    }
}
