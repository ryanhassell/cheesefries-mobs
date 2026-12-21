package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GorillaShootTests {
    @Test void theActualShootCentreMustBeInReachAtThatScale() {
        for(double scale:new double[]{1,1.15}) {
            var feet=new Vec3(-10.1,76,9.9);
            assertTrue(GorillaShoot.reaches(feet,scale,feet.add(.99*scale,.4*scale,0)));
            assertFalse(GorillaShoot.reaches(feet,scale,feet.add(.82*scale,.4*scale,0)));
            assertFalse(GorillaShoot.reaches(feet,scale,feet.add(1.15*scale,.4*scale,0)));
            assertFalse(GorillaShoot.reaches(feet,scale,feet.add(.99*scale,1.4*scale,0)));
        }
    }

    @Test void theShoulderOffsetWorksInEveryDirection() {
        var feet=new Vec3(12.1,75,-2.8);
        for(int degrees=0;degrees<360;degrees+=10) {
            var angle=Math.toRadians(degrees);
            var tip=feet.add(Math.cos(angle)*.99,.4,Math.sin(angle)*.99);
            var target=new GorillaShoot(BlockPos.containing(tip),tip);
            var palm=new Vec3(5.56/16,.4,14.82/16).yRot((float)-Math.toRadians(target.heading(feet)));
            assertTrue(feet.add(palm).distanceTo(tip)<.005);
        }
    }

    @Test void oneReachOneBiteThenSettle() {
        for(int i=-8;i<=GorillaShoot.DURATION*8+8;i++) {
            float t=i/8F;
            float a=GorillaShoot.reach(t),b=GorillaShoot.cup(t);
            assertTrue(a>=0&&b>=0&&a+b<=1.00001F);
            if(t<=0||t>=48)assertEquals(0,a+b,.00001F);
            if(t==GorillaShoot.CONTACT)assertEquals(1,a,.00001F);
            if(t>=25&&t<=36)assertEquals(1,b,.00001F);
            assertTrue(Math.abs(a-GorillaShoot.reach(t-.125F))<.02F);
            assertTrue(Math.abs(b-GorillaShoot.cup(t-.125F))<.02F);
        }
    }
}
