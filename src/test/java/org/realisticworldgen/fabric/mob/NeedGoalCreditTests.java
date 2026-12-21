package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NeedGoalCreditTests {
    private static final BlockPos TARGET=new BlockPos(-16,69,15);
    private static final Vec3 POINT=Vec3.atBottomCenterOf(TARGET.above()).add(.375,0,-.25);

    @Test void drinkUsesTheSelectedSurfaceAndAllowsTheBankAboveIt() {
        for(double height:new double[]{-1,0,1}) {
            var edge=POINT.add(-1.75,height,0);
            assertTrue(NeedGoals.Drink.inReach(edge,TARGET,POINT,1.75));
            assertFalse(NeedGoals.Drink.inReach(edge.add(-.01,0,0),TARGET,POINT,1.75));
        }
        assertFalse(NeedGoals.Drink.inReach(POINT.add(0,34,0),TARGET,POINT,2));
        assertFalse(NeedGoals.Drink.inReach(POINT.add(0,-1.01,0),TARGET,POINT,2));
        assertFalse(NeedGoals.Drink.inReach(POINT.add(0,1.01,0),TARGET,POINT,2));
        assertFalse(NeedGoals.Drink.inReach(POINT.add(200,0,110),TARGET,POINT,2));
    }

    @Test void aRaisedApproachPointCannotMoveTheActualWaterSurface() {
        var raised=POINT.add(0,1,0);
        assertTrue(NeedGoals.Drink.inReach(raised,TARGET,raised,2));
        assertFalse(NeedGoals.Drink.inReach(raised.add(0,1,0),TARGET,raised,2));
    }

    @Test void keepTurfAndHighBrowsingWithinTheOriginalVerticalRange() {
        var edge=POINT.add(1.5,0,0);
        assertTrue(NeedGoals.Forage.inReach(edge,TARGET,POINT,1.5));
        assertFalse(NeedGoals.Forage.inReach(edge.add(.01,0,0),TARGET,POINT,1.5));
        assertTrue(NeedGoals.Forage.inReach(edge,TARGET.above(3),POINT.add(0,2,0),1.5));
        assertFalse(NeedGoals.Forage.inReach(edge,TARGET.above(4),POINT.add(0,3,0),1.5));
        assertFalse(NeedGoals.Forage.inReach(edge.add(0,1.5,0),TARGET,POINT,1.5));
        assertFalse(NeedGoals.Forage.inReach(edge.add(0,0,200),TARGET,POINT,1.5));
    }
}
