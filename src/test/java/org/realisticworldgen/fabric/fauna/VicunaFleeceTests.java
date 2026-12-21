package org.realisticworldgen.fabric.fauna;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.VicunaFleeceGoal.*;

class VicunaFleeceTests {
    @Test void turnsPerpendicularToTheFeederOnEitherSide() {
        for(var offset:new Vec3[]{new Vec3(3,0,0),new Vec3(-3,1,0),new Vec3(2,0,-3),new Vec3(-1,0,-2)}) {
            var forward=Vec3.directionFromRotation(0,flankYaw(45,offset));
            assertEquals(0,forward.dot(offset),.001);
        }
    }

    @Test void neverTurnsThroughTheLongerArc() {
        for(int heading=-360;heading<=360;heading+=5) {
            float yaw=flankYaw(heading,new Vec3(-2,0,.01));
            assertTrue(Math.abs(Mth.wrapDegrees(yaw-heading))<=90);
        }
    }

    @Test void rejectsCrowdingAndVerticalSeparation() {
        assertFalse(inReach(Vec3.ZERO,new Vec3(4,0,0),4));
        assertFalse(inReach(Vec3.ZERO,new Vec3(4,1,0),4));
        assertFalse(inReach(Vec3.ZERO,new Vec3(5,-2,0),4));
        assertTrue(inReach(Vec3.ZERO,new Vec3(5,1,0),4));
    }

    @Test void usesTheActualDistanceToThePlayer() {
        var at=new Vec3(-12,76,22);
        assertTrue(inReach(at,at.add(0,0,8),4));
        assertFalse(inReach(at,at.add(0,1,8),4));
        assertFalse(inReach(at,at.add(0,0,8),16));
    }
}
