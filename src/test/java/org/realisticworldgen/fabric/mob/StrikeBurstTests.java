package org.realisticworldgen.fabric.mob;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** MF-G0g: the ready-after-cooldown core of the cloud left when an animal is struck. */
class StrikeBurstTests {
    @Test void readyFiredAndNotReadyAgainBeforeTheCooldown() {
        var b=new StrikeBurst(6000);
        assertTrue(b.ready(0),"a fresh animal is ready");
        assertTrue(b.fire(100),"fires once");
        assertFalse(b.ready(101));
        assertFalse(b.fire(5000),"not again inside the cooldown");
        assertFalse(b.fire(6099),"one tick short");
        assertEquals(1,b.left(6099));
        assertTrue(b.fire(6100),"and again when it is over");
    }

    @Test void onlyAStrikeWithAnAttackerSpendsIt() {
        var b=new StrikeBurst(600);
        assertFalse(b.fireOn(10,false),"fall damage is no strike");
        assertTrue(b.ready(10),"and spent nothing");
        assertTrue(b.fireOn(10,true));
        assertFalse(b.fireOn(11,true));
    }

    @Test void theClockSurvivesTheNbt() {
        var b=new StrikeBurst(6000);
        b.fire(50);
        var later=new StrikeBurst(6000);
        later.restore(b.readyAt());
        assertFalse(later.ready(60));
        assertTrue(later.ready(6050));
    }

    @Test void theEventAndTheSightRule() {
        assertEquals(97,StrikeBurst.EVENT);
        assertTrue(StrikeBurst.seen(32));
        assertFalse(StrikeBurst.seen(32.1));
        assertThrows(IllegalArgumentException.class,()->new StrikeBurst(-1));
    }
}
