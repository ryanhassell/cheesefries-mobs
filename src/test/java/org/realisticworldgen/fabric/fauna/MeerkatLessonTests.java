package org.realisticworldgen.fabric.fauna;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.Meerkat.*;

class MeerkatLessonTests {
    @org.junit.jupiter.api.BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void aPupNeedsItsOwnPatchWithinView() {
        assertTrue(withinLessonRange(1,0));
        assertTrue(withinLessonRange(16,-1));
        assertFalse(withinLessonRange(.99,0));
        assertFalse(withinLessonRange(16.01,0));
        assertFalse(withinLessonRange(4,1.01));
        assertFalse(withinLessonRange(4,-1.01));
    }

    @Test void evenTheShortestDigHasTimeForALesson() {
        assertTrue(WATCH_DIG>0);
        assertTrue(COPY_DIG>WATCH_DIG);
        assertTrue(WATCH_DIG+COPY_DIG+7<=MeerkatForageGoal.DIG_MIN);
    }
}
