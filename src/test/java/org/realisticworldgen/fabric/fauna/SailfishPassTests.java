package org.realisticworldgen.fabric.fauna;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.Shoal;
import static org.junit.jupiter.api.Assertions.*;

class SailfishPassTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** Open-water trace using PelagicFish's bearing, forward, turn limit, velocity blend and drag.
     *  The old timed launch is the negative control. No entity or world needed. */
    private static double closest(int side,double distance,float yaw,double drift,boolean timed) {
        Vec3 p=new Vec3(-distance,0,0),v=new Vec3(0,0,side*.21);
        float course=0;
        double closest=Double.POSITIVE_INFINITY;
        for(int tick=1;tick<=SailfishPass.LAST_TICK;tick++) {
            var line=new Vec3(0,0,drift*(tick-1)).subtract(p);
            double r=line.horizontalDistance();
            float aim=PelagicFish.bearing(line);
            double speed;
            if(tick<=(timed?140:SailfishPass.LAST_SWEEP)) {
                if(r>6.4) speed=.28;
                else {
                    aim+=side*(90+Math.clamp((float)(3.8-r)*13,-35,35));
                    speed=.21;
                }
            } else if(timed) {
                if(tick<=154) course=aim;
                aim=course;
                speed=.39;
                closest=Math.min(closest,r);
            } else {
                if(tick<=SailfishPass.DASH) {
                    int bank=tick<=SailfishPass.LAST_BANK?side:0;
                    assertTrue(SailfishPass.ready(tick,bank,r,0,1,false));
                }
                speed=SailfishPass.speed(tick);
                if(tick>=SailfishPass.DASH) {
                    if(tick==SailfishPass.DASH) course=aim;
                    assertTrue(SailfishPass.aligned(yaw,course,false));
                    aim=course;
                    closest=Math.min(closest,r);
                }
            }
            yaw=Mth.approachDegrees(yaw,aim,7F);
            v=v.lerp(PelagicFish.forward(yaw).scale(speed),.32);
            p=p.add(v);
            v=v.scale(.96);
        }
        return closest;
    }

    @Test void oldBroadsideDashMissesASmallBallButTheInwardCutCrossesIt() {
        double radius=Shoal.PACKING*Math.cbrt(Shoal.END+1)*1.28;
        for(int side:new int[]{-1,1}) {
            float yaw=side==1?0:180;
            double old=closest(side,3.8,yaw,0,true);
            double cut=closest(side,3.8,yaw,0,false);
            assertTrue(old>radius);
            assertTrue(cut<.25);
        }
    }

    @Test void movingBallsAndBothBankDirections() {
        for(int side:new int[]{-1,1}) for(double drift:new double[]{-.04,-.02,.02,.04})
            for(double reach:new double[]{3.8,6.3}) {
                double miss=closest(side,reach,side==1?30:150,drift,false);
                assertTrue(miss<.65,"closest "+miss);
            }
    }

    @Test void noBlindDashWhenTheSchoolNeverBalledOrTheSailNeverOpened() {
        int t=SailfishPass.LAST_SWEEP+1;
        assertTrue(SailfishPass.ready(t,-1,4,0,.51,false));
        assertFalse(SailfishPass.ready(t,-1,4,0,.50,false));
        assertFalse(SailfishPass.ready(t,0,4,0,1,false));
        assertFalse(SailfishPass.ready(t,1,4,0,1,true));
    }

    @Test void avoidsRemoteTooCloseOrVerticallySeparatedTargets() {
        int t=SailfishPass.DASH;
        assertTrue(SailfishPass.ready(t,0,3,-.6,1,false));
        assertFalse(SailfishPass.ready(t,0,6.5,0,1,false));
        assertFalse(SailfishPass.ready(t,0,.9,0,1,false));
        assertFalse(SailfishPass.ready(t,0,3,.75,1,false));
        assertFalse(SailfishPass.ready(t,0,3,-.75,1,false));
        assertFalse(SailfishPass.ready(t,0,3,0,.2,false));
    }

    @Test void bankThenEightFoldTicksBeforeAcceleration() {
        assertEquals(8,SailfishPass.DASH-SailfishPass.LAST_BANK-1);
        assertTrue(SailfishPass.speed(SailfishPass.LAST_BANK)<.08);
        for(int i=SailfishPass.LAST_BANK+1;i<SailfishPass.DASH;i++)
            assertTrue(SailfishPass.speed(i)<.1);
        assertEquals(.39,SailfishPass.speed(SailfishPass.DASH));
        assertTrue(SailfishPass.LAST_TICK-SailfishPass.DASH<40);
    }

    @Test void anObstacleSteeringOverrideCannotContinueAtDashSpeed() {
        assertTrue(SailfishPass.aligned(-179,179,false));
        assertTrue(SailfishPass.aligned(0,7,false));
        assertFalse(SailfishPass.aligned(0,8,false));
        assertFalse(SailfishPass.aligned(8,100,false));
        assertFalse(SailfishPass.aligned(0,0,true));
    }

    @Test void aDashIsNotASecondTurnTowardsTheSchoolAfterCrossing() {
        float course=PelagicFish.bearing(new Vec3(3,0,0));
        var forward=PelagicFish.forward(course);
        assertTrue(forward.dot(new Vec3(1,0,0))>.999);
        float behind=PelagicFish.bearing(new Vec3(-1,0,0));
        assertFalse(SailfishPass.aligned(course,behind,false));
    }
}
