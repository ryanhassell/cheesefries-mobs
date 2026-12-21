package org.realisticworldgen.fabric.fauna;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CanarySeedLessonTests {
    private final Canary.SeedLesson lesson=new Canary.SeedLesson();
    private final UUID first=new UUID(1,1),second=new UUID(2,2);

    @Test void watchesThenCopiesOneWholeDipAndSettles() {
        lesson.watch(first,100);
        int peaks=0;
        for(int tick=0;tick<=20;tick++) {
            float peck=lesson.advance(100+tick,true);
            assertEquals(tick<8,lesson.watching(100+tick));
            assertEquals(tick<20?first:null,lesson.teacher());
            if(tick<=8||tick==20) assertEquals(0F,peck);
            else assertTrue(peck>0F);
            if(peck==1F) {assertEquals(14,tick);peaks++;}
        }
        assertEquals(1,peaks);
    }

    @Test void secondBirdCannotStealOrRestartTheDemonstration() {
        lesson.watch(first,50);
        lesson.watch(second,56);
        assertEquals(first,lesson.teacher());
        assertEquals(1F,lesson.advance(64,true));
        lesson.advance(70,true);
        lesson.watch(second,209);
        assertNull(lesson.teacher());
        lesson.watch(second,210);
        assertEquals(second,lesson.teacher());
        assertTrue(lesson.watching(210));
    }

    @Test void losingTheAdultBeforeOrDuringTheDipClearsBothPoses() {
        for(int tick:new int[]{0,7,10,14,19}) {
            var interrupted=new Canary.SeedLesson();
            interrupted.watch(first,0);
            assertEquals(0F,interrupted.advance(tick,false));
            assertFalse(interrupted.watching(tick));
            assertNull(interrupted.teacher());
            assertEquals(0F,interrupted.advance(tick+1,true));
            assertFalse(interrupted.ready(100));
        }
    }

    @Test void aMissedWindowNeverPlaysBackLater() {
        lesson.watch(first,0);
        assertEquals(0F,lesson.advance(240,true));
        assertNull(lesson.teacher());
        assertTrue(lesson.ready(240));
        lesson.watch(second,240);
        assertEquals(0F,lesson.advance(239,true));
        assertNull(lesson.teacher());
    }
}
