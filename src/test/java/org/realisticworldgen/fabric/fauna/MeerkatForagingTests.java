package org.realisticworldgen.fabric.fauna;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Meerkat.State;
import org.realisticworldgen.fabric.mob.GroundForage;
import org.realisticworldgen.fabric.mob.GroundForage.Act;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.MeerkatForageGoal.Phase.*;
import static org.realisticworldgen.fabric.fauna.MeerkatForageGoal.poseFor;

class MeerkatForagingTests {
    @Test void approachingADigOrMealLeavesTheGaitFree() {
        assertEquals(State.IDLE,poseFor(DIG,false,false));
        assertEquals(State.IDLE,poseFor(SEEK,false,false));
        assertEquals(State.IDLE,poseFor(NONE,true,true));
        assertEquals(State.FORAGE,poseFor(DIG,false,true));
        assertEquals(State.EAT,poseFor(SEEK,true,false));
        assertEquals(State.EAT,poseFor(EAT,false,false));
        assertEquals(State.EAT,poseFor(FIND,false,false));
    }

    @Test void escapedPreyResetsAllThreeInspections() {
        var trip=new GroundForage<Object>(MeerkatForageGoal.PECKS);
        trip.begin(new Object());
        for(int i=0;i<31;i++)assertEquals(Act.PECK,trip.tick(i,.8,false,()->true));
        assertEquals(Act.WALK,trip.tick(31,4,false,()->true));
        for(int i=0;i<41;i++)assertEquals(Act.PECK,trip.tick(32+i,.8,false,()->true));
        assertEquals(Act.TAKE,trip.tick(73,.8,false,()->true));
        assertEquals(1,trip.taken());
        assertFalse(trip.mayLook(73+GroundForage.COOLDOWN-1,false));
        assertTrue(trip.mayLook(73+GroundForage.COOLDOWN,false));
    }

    @Test void aRefusalOrDisturbanceAtTheLastPeckPreventsTheMeal() {
        for(boolean player:new boolean[]{false,true}) {
            var trip=new GroundForage<Object>(MeerkatForageGoal.PECKS);
            trip.begin(new Object());
            for(int i=0;i<41;i++)assertEquals(Act.PECK,trip.tick(i,.8,false,()->true));
            assertEquals(Act.ABORT,trip.tick(41,.8,player,()->player));
            assertEquals(0,trip.taken());
            assertFalse(trip.busy());
        }
    }
}
