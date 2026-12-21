package org.realisticworldgen.fabric.fauna;

import java.util.ArrayList;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.FlamingoRules.*;

class FlamingoRefugeTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final Vec3 START=new Vec3(.5,65,.5);

    @Test void nearbyCrouchingObserverAndWalkerHaveIndependentThresholds() {
        assertFalse(disturbed(49,true,0));
        assertTrue(disturbed(81,false,0));
        for(boolean sneak:new boolean[]{true,false}) {
            double reach=sneak?6:12;
            assertTrue(disturbed(reach*reach,sneak,0));
            assertFalse(disturbed(Math.nextUp(reach*reach),sneak,0));
            assertTrue(disturbed((reach+.5)*(reach+.5),sneak,.4*Math.sqrt(2)));
        }
    }

    @Test void emptyShoreKeepsTheOriginalColumnAndDistance() {
        var tried=new ArrayList<BlockPos>();
        var at=landingAim(START,0,0,42,c->{tried.add(c);return c.atY(73);},c->true);
        assertEquals(new BlockPos(42,73,0),at);
        assertEquals(1,tried.size());
    }

    @Test void turnStaysAwayFromAlarmAndKeepsOriginalFlightLength() {
        for(int turn=0;turn<16;turn++)for(double jitter:new double[]{-.55,0,.55}) {
            double angle=turn*Math.PI/8;
            var away=new Vec3(Math.cos(angle),0,Math.sin(angle));
            var original=landingAim(START,angle,jitter,42,c->c,c->true);
            var result=landingAim(START,angle,jitter,42,c->c,c->c.distSqr(original)>144);
            assertNotNull(result);
            Vec3 step=Vec3.atBottomCenterOf(result).subtract(START);
            assertTrue(step.dot(away)>0);
            assertEquals(42,step.length(),.71);
            assertTrue(result.distSqr(original)>144);
        }
    }

    @Test void triesTheOtherFlankWithoutInspectingAnUnloadedSite() {
        var tried=new ArrayList<BlockPos>();
        var result=landingAim(START,0,0,42,c->c.getZ()<0?null:c,c->{
            tried.add(c);
            assertTrue(c.getZ()>=0);
            return c.getZ()>0;
        });
        assertNotNull(result);
        assertTrue(result.getZ()>0);
        assertEquals(2,tried.size());
    }

    @Test void loadedBoundaryShortensFlightButACrowdCannotForceAShortHop() {
        assertEquals(new BlockPos(26,65,0),landingAim(START,0,0,42,c->c.getX()<=26?c:null,c->true));
        assertNull(landingAim(START,0,0,42,c->null,c->{fail("checked missing shore");return true;}));
        var tried=new ArrayList<BlockPos>();
        assertNull(landingAim(START,0,0,60,c->c,c->{tried.add(c);return false;}));
        assertEquals(12,tried.size(),"three columns at 60, 52, 44 and 36 blocks");
    }
}
