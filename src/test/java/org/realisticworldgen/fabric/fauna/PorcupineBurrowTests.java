package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PorcupineBurrowTests {
    @Test void everyAllowedHitboxStaysOutsideTheThreeBurrowCells() {
        var mouth=new BlockPos(-16,66,15);
        for(var out:Direction.Plane.HORIZONTAL) {
            var site=new PorcupineBurrow.Entrance(mouth,out);
            assertEquals(mouth.relative(out.getOpposite(),2),site.chamber());
            assertTrue(site.aligned(site.rest()));
            assertTrue(site.aligned(site.turn()));
            var tunnel=new AABB(mouth).minmax(new AABB(site.chamber()));
            for(int i=84;i<=215;i++) {
                var feet=site.outside(i*.01);
                var box=new AABB(feet.x()-.33,feet.y(),feet.z()-.33,feet.x()+.33,feet.y()+.66,feet.z()+.33);
                assertFalse(box.intersects(tunnel));
            }
            assertFalse(site.aligned(site.outside(.83)));
            assertFalse(site.aligned(site.outside(2.2)));
            assertFalse(site.aligned(site.rest().add(0,.05,0)));
            var side=out.getClockWise();
            assertFalse(site.aligned(site.turn().add(side.getStepX()*.18,0,side.getStepZ()*.18)));
        }
    }

    @Test void everyReverseStepCanCoastToAStopBeforeTheBurrow() {
        // Vanilla ground drag on the allowed bank materials, with no more AI input after interruption.
        double retention=.91*.60;
        for(int i=25;i<=700;i++) {
            double remaining=i*.001;
            double step=PorcupineBurrow.speed(remaining,true);
            assertTrue(step>0&&step<=.092);
            assertTrue(step/(1-retention)<remaining);
        }
    }

    @Test void aWarningNeverBelongsToTheShelterGoal() {
        assertTrue(PorcupineBurrow.sheltering(Porcupine.Work.REVERSE));
        assertTrue(PorcupineBurrow.sheltering(Porcupine.Work.DOZE));
        assertTrue(PorcupineBurrow.sheltering(Porcupine.Work.TUCK));
        assertFalse(PorcupineBurrow.sheltering(Porcupine.Work.RATTLE));
        assertFalse(PorcupineBurrow.sheltering(Porcupine.Work.BACK));
        assertFalse(PorcupineBurrow.sheltering(Porcupine.Work.ESCAPE));
    }
}
