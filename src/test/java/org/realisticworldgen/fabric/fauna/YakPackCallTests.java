package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.Yak.PackCall.*;

class YakPackCallTests {
    @Test void pointAtThePackNotItsNeighbour() {
        var eye=new Vec3(0,1.25,0);
        var forward=new Vec3(0,0,1);
        var body=new AABB(-.65,0,9.35,.65,1.6,10.65);
        assertTrue(aimed(eye,forward,body));
        assertFalse(aimed(eye,forward,body.move(2,0,0)));
        assertFalse(aimed(eye,forward,body.move(0,0,8)));
        assertFalse(aimed(eye,forward.reverse(),body));
    }

    @Test void watchBeforeWalkingAndDoNotRequireWalkingBackwards() {
        for(int i=0;i<8;i++) {
            assertEquals(LOOK,step(i,64,true,true));
            assertEquals(STOP,step(i,64,true,false));
        }
        assertEquals(PATH,step(8,64,true,false));
        assertEquals(WALK,step(9,64,true,false));
    }

    @Test void arrivalNeedsLessRoomThanStartingAndLossStopsEvenOnAPathTick() {
        assertEquals(STOP,step(0,15.99,true,true));
        assertEquals(LOOK,step(0,16,true,true));
        assertEquals(LOOK,step(0,256,true,true));
        assertEquals(STOP,step(8,256.01,true,true));
        assertEquals(WALK,step(10,6.26,true,false));
        assertEquals(STOP,step(10,6.25,true,false));
        for(int tick:new int[]{0,5,8,9,28,127})assertEquals(STOP,step(tick,100,false,true));
    }

    @Test void atMostSixPathRequestsPerCall() {
        int attempts=0;
        for(int tick=0;tick<128;tick++) {
            var intent=step(tick,36,true,true);
            if(intent==PATH) {assertEquals(8+20*attempts,tick);attempts++;}
        }
        assertEquals(6,attempts);
        assertEquals(STOP,step(128,36,true,true));
    }

    @Test void onlyTheYakWalkingInCompletesTheCall() {
        var start=new Vec3(10,65,-7);
        assertFalse(arrived(19,4,null,start));
        assertFalse(arrived(19,4,start,start));
        assertFalse(arrived(19,4,start,start.add(.5,-2,0)));
        assertTrue(arrived(19,4,start,start.add(-1,0,0)));
    }

    @Test void arrivalUsesTheSameDistanceAndTimeoutAsTheCall() {
        var end=new Vec3(2,0,0);
        assertFalse(arrived(NOTICE,4,Vec3.ZERO,end));
        assertTrue(arrived(NOTICE+1,6.25,Vec3.ZERO,end));
        assertFalse(arrived(24,6.26,Vec3.ZERO,end));
        assertTrue(arrived(127,4,Vec3.ZERO,end));
        assertFalse(arrived(128,4,Vec3.ZERO,end));
    }
}
