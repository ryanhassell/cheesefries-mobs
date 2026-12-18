package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.GorillaWarning.Response.*;

class GorillaWarningTests {
    @Test void anInfantWalkingTowardsAVisitorCantTriggerTheCharge() {
        var visitor=new Vec3(6,0,0);
        for(int x=0;x<=6;x++)assertFalse(BluffChargeGoal.closing(visitor,visitor,new Vec3(x,0,0)));
        assertFalse(BluffChargeGoal.closing(visitor,new Vec3(7,0,0),Vec3.ZERO));
        assertTrue(BluffChargeGoal.closing(visitor,new Vec3(5,0,0),Vec3.ZERO));
    }
    @Test void twoBluffsFollowedByAnApproachToTheYoungWithinOneMinute() {
        var w=new GorillaWarning();
        assertEquals(BLUFF,w.assess(10,true,false,true,true));
        w.bluffed(30);
        assertEquals(BLUFF,w.assess(500,true,false,true,true));
        w.bluffed(520);
        assertEquals(NONE,w.assess(560,true,false,false,true));
        assertEquals(BLUFF,w.assess(560,true,false,true,false));
        assertEquals(STRIKE,w.assess(570,true,false,true,true));
        assertEquals(BLUFF,w.assess(1231,true,false,true,true));
        assertFalse(w.expired(1231));
        w.bluffed(1251);
        assertEquals(STRIKE,w.assess(1280,true,false,true,true));
        assertTrue(w.expired(2452));
    }
    @Test void neverStrikeAnIneligibleVisitor() {
        var w=new GorillaWarning();
        assertEquals(NONE,w.assess(30,false,true,true,true));
        assertEquals(STRIKE,w.assess(60,true,true,false,false));
        assertEquals(20,GorillaWarning.BEAT);
        assertEquals(200,GorillaWarning.COOLDOWN);
    }
}
