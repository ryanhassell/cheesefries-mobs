package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.TradeRatGoal;
import static org.junit.jupiter.api.Assertions.*;

class WoodratDenTapTests {
    @Test void onlyARecentTradeAtTheHomewardHandoffQualifies() {
        var home=new BlockPos(-1,10,0);
        var at=Vec3.atBottomCenterOf(home);
        long trade=1L<<35;
        assertFalse(WoodratDenTap.arrival(-1,2,home,at));
        assertFalse(WoodratDenTap.arrival(trade,trade,home,at));
        assertTrue(WoodratDenTap.arrival(trade,trade+1,home,at));
        assertFalse(WoodratDenTap.arrival(trade,trade+2,null,at));
        assertTrue(WoodratDenTap.arrival(trade,trade+2,home,at.add(2.19,0,0)));
        assertFalse(WoodratDenTap.arrival(trade,trade+2,home,at.add(2.21,0,0)));
        assertFalse(WoodratDenTap.arrival(trade,trade+2,home,at.add(0,-2,0)));
        assertTrue(WoodratDenTap.arrival(trade,trade+TradeRatGoal.HOME_GIVE_UP,home,at));
        assertFalse(WoodratDenTap.arrival(trade,trade+TradeRatGoal.HOME_GIVE_UP+1,home,at));
    }

    @Test void returnStrideCanCoastButThePlateCannotDragDuringATap() {
        for(double initial:new double[]{0,.11,.14,.19}) {
            double speed=initial,drift=0;
            for(int tick=0;tick<WoodratDenTap.DURATION;tick++) {
                assertTrue(WoodratDenTap.steady(tick,drift*drift,speed*speed));
                if(tick<4)drift=0;
                drift+=speed;
                speed*=.546;
            }
        }
        assertFalse(WoodratDenTap.steady(0,0,.21*.21));
        assertFalse(WoodratDenTap.steady(WoodratDenTap.FIRST,0,.03*.03));
        assertFalse(WoodratDenTap.steady(WoodratDenTap.SECOND,.11*.11,0));
    }

    @Test void soundFollowsThePlateIncludingScaledYoungAndNegativeCoordinates() {
        var at=new Vec3(15.8,-44,-.2);
        for(float scale:new float[]{.57F,1})for(int yaw=-180;yaw<=180;yaw+=5) {
            var tip=WoodratDenTap.contact(at,yaw,scale);
            assertEquals(.493*scale,tip.distanceTo(at),.0001);
            assertEquals(at.y,tip.y);
            assertEquals(.493*scale,tip.subtract(at).dot(Vec3.directionFromRotation(0,yaw)),.0001);
        }
        assertEquals(new BlockPos(16,-45,-1),BlockPos.containing(WoodratDenTap.contact(at,-90,1)).below());
    }
}
