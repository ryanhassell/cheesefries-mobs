package org.realisticworldgen.fabric.fauna;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SavannaCallTests {
    @Test void eachMorningHasOneIdentityAcrossTheClockWrap() {
        for(long start:new long[]{-24000L,0,24000L,48000L}) {
            assertEquals(SavannaCalls.morning(start-1500),SavannaCalls.morning(start+1799));
            assertNotEquals(SavannaCalls.morning(start-1501),SavannaCalls.morning(start));
            assertFalse(SavannaCalls.night(start+12999));
            assertTrue(SavannaCalls.night(start+13000));
            assertTrue(SavannaCalls.night(start+22499));
            assertFalse(SavannaCalls.night(start+22500));
        }
    }

    @Test void repeatedInvitationsCannotDelayOrMultiplyTheReply() {
        var reply=new SavannaCalls.Reply();
        reply.invite(24);
        for(int i=0;i<23;i++) {
            assertFalse(reply.tick(true));
            reply.invite(24);
        }
        assertTrue(reply.tick(true));
        assertFalse(reply.pending());
        for(int i=0;i<50;i++) assertFalse(reply.tick(true));
    }

    @Test void alarmCancelsEvenOnTheTickOfTheAnswer() {
        var reply=new SavannaCalls.Reply();
        reply.invite(20);
        for(int i=0;i<19;i++) assertFalse(reply.tick(true));
        assertFalse(reply.tick(false));
        assertFalse(reply.pending());
        assertFalse(reply.tick(true));
    }
}
