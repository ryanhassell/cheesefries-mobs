package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HedgehogWormOfferTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void stopsInFeedingReachWithoutEnteringTheCurlRadius() {
        var feet=new Vec3(15.5,70,-.5);
        for(int i=0;i<16;i++)for(double d:new double[]{2.1,2.5,3,4,4.49}) {
            double angle=i*Math.PI/8;
            var hand=feet.add(Math.cos(angle)*d,0,Math.sin(angle)*d);
            var stop=Hedgehog.WormOfferGoal.destination(feet,hand);
            assertNotNull(stop);
            assertEquals(Math.min(d,2.5),stop.distanceTo(hand),1e-6);
            assertFalse(Hedgehog.rollsAt(stop.distanceTo(hand)));
            assertEquals(d,feet.distanceTo(stop)+stop.distanceTo(hand),1e-6,"no overshoot");
        }
    }

    @Test void noStepForThreatsLedgesOrLongRangeLures() {
        var feet=new Vec3(8.5,64,8.5);
        assertNull(Hedgehog.WormOfferGoal.destination(feet,feet));
        assertNull(Hedgehog.WormOfferGoal.destination(feet,feet.add(-2,0,0)));
        assertNull(Hedgehog.WormOfferGoal.destination(feet,feet.add(0,0,4.51)));
        assertNull(Hedgehog.WormOfferGoal.destination(feet,feet.add(3,-.5,0)));
        assertNull(Hedgehog.WormOfferGoal.destination(feet,feet.add(3,1,0)));
        assertEquals(feet.add(0,0,2),Hedgehog.WormOfferGoal.destination(feet,feet.add(0,0,4.5)));
    }
}
