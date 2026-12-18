package org.realisticworldgen.fabric;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.BearEncounter.Response.*;

class BearEncounterTests {
    private final UUID player=UUID.randomUUID();
    private final BearEncounter state=new BearEncounter();

    @Test void advanceVersusPass() {
        for(int i=0;i<12;i++) assertEquals(WATCH,state.observe(player,true,true,true,i>4,i*.3,2,0,0,5));
        state.reset();
        for(int i=0;i<3;i++) assertEquals(WATCH,state.observe(player,true,true,true,false,i*.28,2,0,8,0));
        assertEquals(RETREAT,state.observe(player,true,true,true,false,.84,2,0,8,0));
    }

    @Test void crouchingWorksSoonerButWalkingDoesNot() {
        for(int i=0;i<20;i++) assertEquals(WATCH,state.observe(player,false,true,false,true,i*.06,0,0,8,0));
        for(int i=1;i<5;i++) assertEquals(WATCH,state.observe(player,false,true,false,true,1.14,0,0,8,0));
        assertEquals(SETTLE,state.observe(player,false,true,false,true,1.14,0,0,8,0));
        assertEquals(WATCH,state.observe(player,false,true,false,true,1.2,0,0,8,0));
    }

    @Test void stillnessIsIndividualAndIndifferentToTheBearsOwnMotion() {
        for(int i=0;i<12;i++) assertEquals(WATCH,state.observe(player,false,true,false,false,0,0,0,6-i*.25,0));
        assertEquals(SETTLE,state.observe(player,false,true,false,false,0,0,0,3,0));
        assertEquals(WATCH,state.observe(UUID.randomUUID(),false,true,false,false,0,0,0,3,0));
    }

    @Test void noRushThroughWallsOrWhenRunningAway() {
        for(int i=0;i<15;i++) assertEquals(WATCH,state.observe(player,true,false,true,false,i*.28,0,0,9,0));
        for(int i=14;i>=0;i--) assertEquals(WATCH,state.observe(player,true,true,true,false,i*.28,0,0,9,0));
    }
}
