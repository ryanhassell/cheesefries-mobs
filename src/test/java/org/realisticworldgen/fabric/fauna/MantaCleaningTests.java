package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.MantaCleaningStation.*;

class MantaCleaningTests {
    @Test void theFishStaysOnItsOwnSideAndBelowTheDisc() {
        var origin=new Vec3(2.2,46.1,-3.1);
        for(float scale:new float[]{.9F,1,1.1F}) for(int yaw=0;yaw<360;yaw+=15) {
            Vec3 previous=null;
            for(int t=0;t<=INSPECT;t++) {
                var a=point(origin,yaw,scale,1,t);
                var b=point(origin,yaw,scale,-1,t);
                assertTrue(a.y+.23<origin.y&&b.y+.23<origin.y);
                assertEquals(0,a.subtract(b).dot(Vec3.directionFromRotation(0,yaw)),1e-5);
                assertTrue(a.distanceTo(b)>2.2*scale);
                if(previous!=null) assertTrue(a.distanceTo(previous)<.03);
                previous=a;
            }
        }
    }
    @Test void twoInspectionsThenOutToOpenWater() {
        var ray=Vec3.ZERO;
        var start=point(ray,0,1,1,0);
        for(int t:new int[]{INSPECT/4,3*INSPECT/4})
            assertEquals(.15,point(ray,0,1,1,t).y-start.y,1e-6);
        assertEquals(start.y,point(ray,0,1,1,INSPECT/2).y,1e-6);
        var end=point(ray,0,1,1,INSPECT+1);
        assertTrue(end.x>start.x+.8&&end.y<start.y);
    }
}
