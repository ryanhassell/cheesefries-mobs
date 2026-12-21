package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class JaguarLookoutTests {
    @Test void sweepStaysOverTheSamePatchAndReturnsToCentreForEveryCheck() {
        var water=new BlockPos(-17,65,15);
        for(var out:Direction.Plane.HORIZONTAL) {
            var lookout=new JaguarLookout(water,out);
            var middle=lookout.focus(0);
            for(int age=0;age<=JaguarLookout.WAIT;age++) {
                var focus=lookout.focus(age);
                assertEquals(water,BlockPos.containing(focus));
                assertEquals(middle.y,focus.y);
                var offset=focus.subtract(middle);
                assertEquals(0,offset.x*out.getStepX()+offset.z*out.getStepZ(),1e-8);
                if(age%JaguarLookout.CHECK==0)assertTrue(offset.lengthSqr()<1e-8);
            }
            assertEquals(.88,lookout.focus(18).distanceTo(lookout.focus(54)),1e-6);
        }
    }

    @Test void lookoutAndNormalDiveHaveTheSameReachLimits() {
        assertTrue(JaguarLookout.inReach(new Vec3(1.5,-4.9,0)));
        assertTrue(JaguarLookout.inReach(new Vec3(-4,-3.71,0)));
        assertFalse(JaguarLookout.inReach(new Vec3(0,-3,1.49)));
        assertFalse(JaguarLookout.inReach(new Vec3(4,-3,3)));
        assertFalse(JaguarLookout.inReach(new Vec3(0,-.92,3)));
        assertFalse(JaguarLookout.inReach(new Vec3(0,-4.91,3)));
    }
}
