package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.SnowLeopardDefendGoal.Step.*;

class WildlifeGoalTests {
    @Test void startledLureCancelsThePendingGulpAndMovesItsPost() {
        var lure = new AnglerfishGoals.Lure();
        lure.tell.begin();
        lure.tell.tick();
        var post = new Vec3(1, 2, 3);
        lure.startle(100, 60, post);
        assertFalse(lure.tell.winding());
        assertFalse(lure.tell.strike());
        assertTrue(lure.dark(159));
        assertFalse(lure.dark(160));
        assertEquals(post, lure.post);
        assertEquals(post, lure.backTo);
    }

    @Test void separateFishKeepIndependentClocks() {
        var a = new AnglerfishGoals.Lure();
        var b = new AnglerfishGoals.Lure();
        a.ate(25, 60);
        assertTrue(a.sated(26));
        assertFalse(b.sated(26));
        assertTrue(a.postDue(26, 200));
        a.postTaken(26);
        assertFalse(a.postDue(27, 200));
    }

    @Test void onlyProvokedAdultsDefend() {
        for (boolean hit : new boolean[]{true,false}) {
            for (boolean peaceful : new boolean[]{true,false}) {
                for (boolean cub : new boolean[]{true,false}) {
                    var round = new SnowLeopardDefendGoal.Round();
                    assertEquals(hit && !peaceful && !cub ? HISS : NONE, round.begin(hit, peaceful, cub));
                }
            }
        }
        assertFalse(SnowLeopardDefendGoal.counts(true, false));
        assertFalse(SnowLeopardDefendGoal.counts(false, true));
    }

    @Test void anAttackerCanRetreatDuringTheWarning() {
        for (boolean retreats : new boolean[]{true,false}) {
            var round = new SnowLeopardDefendGoal.Round();
            assertEquals(HISS, round.begin(true, false, false));
            for (int i = 0; i < SnowLeopardDefendGoal.HISS_TICKS; i++)
                assertEquals(HISS, round.tick(true, false, 1, 2));
            assertEquals(retreats ? STOP : SWIPE, round.tick(true, false, retreats ? 3 : 1, 2));
            assertEquals(STOP, round.tick(true, false, 1, 2));
        }
    }
}
