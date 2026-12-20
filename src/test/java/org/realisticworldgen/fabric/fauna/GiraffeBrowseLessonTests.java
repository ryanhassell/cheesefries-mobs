package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.BrowseHighGoal;
import org.realisticworldgen.fabric.mob.Mind;

import static org.junit.jupiter.api.Assertions.*;

class GiraffeBrowseLessonTests {
    @Test void bothFlanksAndAdultSizesUseTheRaisedLipAndEndAtTheCalf() {
        var feet=new Vec3(2.5,2,1.5);
        for(boolean bull:new boolean[]{false,true}) for(int side:new int[]{-1,1}) {
            var young=feet.add(2*side,0,1);
            var r=GiraffeBrowseLessonGoal.reach(feet,young,0,bull);
            assertNotNull(r);
            assertEquals(6,r.leaf().getY());
            assertEquals(bull?4:3,r.leaf().getZ());
            assertEquals(.28*side,r.release().x-feet.x,1e-6);
            assertEquals(.61,r.catchAt().subtract(young).horizontalDistance(),1e-6);
            assertEquals(1.77,r.catchAt().y-young.y,1e-6);
            assertTrue(side*r.calfYaw()>0);
            var previous=r.release();
            double fall=0;
            for(int tick=GiraffeBrowseLessonGoal.PLUCK+1;tick<=GiraffeBrowseLessonGoal.CATCH;tick++) {
                var point=r.fleck(tick);
                assertTrue(previous.y-point.y>fall);
                assertTrue(point.subtract(young).horizontalDistance()<previous.subtract(young).horizontalDistance());
                fall=previous.y-point.y;
                previous=point;
            }
            assertEquals(0,previous.distanceTo(r.catchAt()),1e-6);
        }
    }

    @Test void rejectsOverlapRearCliffsLargeGapsAndFractionalFooting() {
        for(var young:new Vec3[]{new Vec3(1.4,0,2),new Vec3(-2,0,-1),new Vec3(2,1,2),new Vec3(3,0,1)})
            assertNull(GiraffeBrowseLessonGoal.reach(Vec3.ZERO,young,0,false));
        assertNull(GiraffeBrowseLessonGoal.reach(new Vec3(0,.5,0),new Vec3(2,.5,2),0,false));
        var rotated=GiraffeBrowseLessonGoal.reach(Vec3.ZERO,new Vec3(-1,0,-2),90,false);
        assertNotNull(rotated);
        assertEquals(-2.114,rotated.release().x,1e-6);
        assertEquals(-.28,rotated.release().z,1e-6);
    }

    @Test void lessonFitsShortestMealAndNeverOutranksNeeds() {
        assertTrue(GiraffeBrowseLessonGoal.DURATION+12<=BrowseHighGoal.BROWSE_MIN);
        assertTrue(GiraffeBrowseLessonGoal.COOLDOWN>BrowseHighGoal.BROWSE_MAX);
        for(boolean calf:new boolean[]{false,true}) {
            assertTrue(GiraffeBrowseLessonGoal.calm(Mind.Need.NONE,calf));
            assertTrue(GiraffeBrowseLessonGoal.calm(Mind.Need.COMPANY,calf));
            assertEquals(!calf,GiraffeBrowseLessonGoal.calm(Mind.Need.HUNGER,calf));
            for(var need:new Mind.Need[]{Mind.Need.SAFETY,Mind.Need.THIRST,Mind.Need.REST})
                assertFalse(GiraffeBrowseLessonGoal.calm(need,calf));
        }
    }
}
