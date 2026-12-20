package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.BelugaBubbleRingGoal.*;

class BelugaBubbleRingTests {
    @Test void aVerticalRingFitsTheCheckedWaterAtEveryHeadingAndAdultSize() {
        for(double scale:new double[]{.8,1,1.12,1.2}) for(int yaw=0;yaw<360;yaw+=15) {
            var ring=new Ring(new Vec3(.75,9.5,-.1),Vec3.directionFromRotation(0,yaw),scale);
            for(boolean spread:new boolean[]{false,true}) {
                Vec3 average=Vec3.ZERO;
                for(int i=0;i<POINTS;i++) {
                    var p=ring.point(i,spread);
                    var delta=p.subtract(ring.center(spread));
                    assertEquals(0,delta.dot(ring.forward()),1e-6);
                    assertEquals(scale*(spread?.82:.51),delta.length(),1e-5);
                    assertTrue(ring.impulse(i,spread).dot(delta)>0);
                    assertTrue(ring.lane().contains(p));
                    average=average.add(p);
                }
                assertTrue(average.scale(1D/POINTS).distanceTo(ring.center(spread))<1e-6);
            }
            assertEquals(2.25,ring.along(ring.center(true)),1e-5);
        }
    }

    @Test void secondRimFollowsTheBubblesAsTheyExpand() {
        var ring=new Ring(Vec3.ZERO,new Vec3(0,0,1),1);
        for(int i=0;i<POINTS;i++) {
            // Vanilla BUBBLE, mean trajectory without its small random jitter.
            var p=ring.point(i,false);
            var v=ring.impulse(i,false).scale(.2);
            for(int t=0;t<REFRESH;t++) {
                v=v.add(0,.002,0);
                p=p.add(v);
                v=v.scale(.85);
            }
            assertEquals(.82,p.distanceTo(ring.center(true)),.065);
            assertEquals(ring.center(true).z,p.z,.03);
        }
        assertTrue(2*POINTS<=30);
    }
}
