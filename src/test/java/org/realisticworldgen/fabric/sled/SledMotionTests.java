package org.realisticworldgen.fabric.sled;

import net.minecraft.world.entity.player.Input;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.sled.SledMotion.Surface;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.sled.SledMotion.Surface.*;
import static org.realisticworldgen.fabric.sled.SledMotion.drive;

class SledMotionTests {
    private static final Input GO = new Input(true, false, false, false, false, false, false);
    private static final Input BACK = new Input(false, true, false, false, false, false, false);
    private static final Input STOP = new Input(true, false, false, false, true, false, false);
    private static final Input LEFT = new Input(true, false, true, false, false, false, false);
    private static final Input RIGHT = new Input(true, false, false, true, false, false, false);

    private static double run(double speed, Input input, Surface surface, int count, boolean sleigh, int ticks) {
        for (int i = 0; i < ticks; i++) speed = drive(speed, 0, input, surface, count, sleigh, false).speed();
        return speed;
    }

    @Test void teamAndSurfaceLimitSpeedEvenWhenLeavingIce() {
        for (int dogs = 1; dogs <= 4; dogs++) {
            double cap = .18 + .06 * dogs;
            double firstSecond = run(0, GO, SNOW, dogs, false, 20);
            assertTrue(firstSecond > 0 && firstSecond < cap);
            assertEquals(cap, run(firstSecond, GO, SNOW, dogs, false, 80), 1e-9);
            if (dogs % 2 == 0) assertEquals(cap, run(0, GO, SNOW, dogs / 2, true, 100), 1e-9);
        }
        assertEquals(.48, run(0, GO, ICE, 2, true, 100));
        assertEquals(.42, run(.48, GO, SNOW, 4, false, 1));
        assertEquals(.07, run(.48, GO, LAND, 4, false, 1));
        assertEquals(.07, run(0, GO, LAND, 2, true, 100));
    }

    @Test void lineUpAtRestThenSteerInEitherDirectionWithoutYawJumps() {
        var leftOnly = new Input(false, false, true, false, false, false, false);
        var lined = drive(0, 0, leftOnly, SNOW, 1, false, false);
        assertEquals(0, lined.speed());
        assertTrue(lined.yaw() < 0 && lined.yaw() > -5);
        assertTrue(drive(0, 0, LEFT, SNOW, 1, false, false).yaw() < 0);
        var l = drive(.42, -179, LEFT, SNOW, 4, false, false);
        var r = drive(.42, 179, RIGHT, SNOW, 4, false, false);
        assertEquals(-l.yaw(), r.yaw());
        assertTrue(r.yaw() > 180 && r.yaw() < 184);
        assertTrue(drive(.42, 179, RIGHT, ICE, 4, false, false).yaw() < r.yaw());
        var both = new Input(true, false, true, true, false, true, true);
        assertEquals(drive(.1, 12, GO, ICE, 1, true, false), drive(.1, 12, both, ICE, 1, true, false));
    }

    @Test void brakingHitsZeroBeforeReverseAndBeforeRestart() {
        for (var ground : new Surface[]{SNOW, ICE, LAND}) {
            double v = run(0, GO, ground, 4, false, 80);
            for (int i = 0; i < 20 && v > 0; i++) v = run(v, BACK, ground, 4, false, 1);
            assertEquals(0, v);
            v = run(v, BACK, ground, 4, false, 1);
            assertTrue(v < 0 && v >= -.004);
            v = run(v, BACK, ground, 4, false, 80);
            assertEquals(ground == LAND ? -.025 : -.09, v);
            for (int i = 0; i < 4 && v < 0; i++) v = run(v, GO, ground, 4, false, 1);
            assertEquals(0, v);
            assertTrue(run(v, GO, ground, 4, false, 1) > 0);
        }
    }

    @Test void coastEndsInBothDirectionsAndJumpOverridesThrottle() {
        assertTrue(run(.42, Input.EMPTY, ICE, 4, false, 60) > .2);
        assertEquals(0, run(.42, Input.EMPTY, SNOW, 4, false, 60));
        var conflict = new Input(true, true, false, false, false, false, false);
        for (double start : new double[]{-.09, 0, .48}) {
            double v = start;
            for (int i = 0; i < 180; i++) {
                double next = run(v, Input.EMPTY, ICE, 4, false, 1);
                assertTrue(Math.abs(next) <= Math.abs(v) && next * v >= 0);
                v = next;
            }
            assertEquals(0, v);
            assertEquals(0, run(start, STOP, ICE, 4, false, 6));
            assertEquals(0, run(start, conflict, ICE, 4, false, 6));
        }
    }

    @Test void noRunawayWhenBlockedOrUnhitched() {
        stopped(WATER, 4, false, false);
        stopped(ICE, 2, true, true);
        stopped(SNOW, 0, false, false);
        stopped(ICE, -1, true, false);
        stopped(ICE, 3, true, false);
        stopped(ICE, 5, false, false);
        stopped(null, 1, false, false);
        var safe = drive(Double.NaN, Float.POSITIVE_INFINITY, null, ICE, 2, true, false);
        assertEquals(0, safe.speed());
        assertEquals(0, safe.yaw());
    }

    private static void stopped(Surface ground, int count, boolean sleigh, boolean strained) {
        double v = .48;
        for (int i = 0; i < 5; i++) {
            var next = drive(v, 35, RIGHT, ground, count, sleigh, strained);
            assertEquals(35, next.yaw());
            assertTrue(next.speed() >= 0 && next.speed() <= v);
            v = next.speed();
        }
        assertEquals(0, v);
        assertEquals(0, drive(-.09, 35, BACK, ground, count, sleigh, strained).speed());
    }
}
