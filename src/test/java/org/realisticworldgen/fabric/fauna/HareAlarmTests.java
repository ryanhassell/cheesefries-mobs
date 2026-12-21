package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.Senses.Sense;
import org.realisticworldgen.fabric.mob.WaryGoal.Stage;

import static org.junit.jupiter.api.Assertions.*;

class HareAlarmTests {
    @Test void onlyTheOuterPartOfTheFreezeHoldBecomesAWatch() {
        for(double flight:new double[]{4,6.8}) {
            assertEquals(Stage.WATCH,HareAlarm.reaction(Stage.FREEZE,flight+.1,flight,12,.6F,Sense.SIGHT));
            assertEquals(Stage.WATCH,HareAlarm.reaction(Stage.FREEZE,12,flight,12,.4F,Sense.SOUND));
            assertEquals(Stage.FREEZE,HareAlarm.reaction(Stage.FREEZE,flight,flight,12,.6F,Sense.SIGHT));
            assertEquals(Stage.FREEZE,HareAlarm.reaction(Stage.FREEZE,13,flight,12,.4F,Sense.SIGHT));
            assertEquals(Stage.FREEZE,HareAlarm.reaction(Stage.FREEZE,9,flight,12,1,Sense.SIGHT));
            assertEquals(Stage.FREEZE,HareAlarm.reaction(Stage.FREEZE,9,flight,12,.5F,Sense.NONE));
            assertEquals(Stage.FLEE,HareAlarm.reaction(Stage.FLEE,10,flight,12,.4F,Sense.SIGHT));
            assertNull(HareAlarm.reaction(null,10,flight,12,.4F,Sense.SIGHT));
        }
    }

    @Test void aWarningRaisesHeadsButDoesNotRelayOrRestartOnLanding() {
        var alarm=new HareAlarm();
        assertEquals(Stage.WATCH,HareAlarm.reaction(Stage.FREEZE,16,4,12,.7F,Sense.TOLD));
        assertFalse(alarm.begin(0,Stage.WATCH,Sense.TOLD,true));
        assertFalse(alarm.begin(1,Stage.WATCH,Sense.SIGHT,true));
        assertFalse(alarm.begin(2,null,Sense.NONE,false));
        assertFalse(alarm.begin(3,Stage.WATCH,Sense.SIGHT,false));
        assertFalse(alarm.begin(4,Stage.WATCH,Sense.SIGHT,true));
    }

    @Test void aLongWatchAndRapidReturnsProduceOnlyOneAlarm() {
        var alarm=new HareAlarm();
        assertTrue(alarm.begin(10,Stage.WATCH,Sense.SIGHT,true));
        assertFalse(alarm.begin(20,Stage.FLEE,Sense.SIGHT,true));
        assertFalse(alarm.begin(109,Stage.WATCH,Sense.SOUND,true));
        assertFalse(alarm.begin(210,Stage.WATCH,Sense.SIGHT,true));
        assertFalse(alarm.begin(211,null,Sense.NONE,false));
        assertTrue(alarm.begin(212,Stage.WATCH,Sense.SCENT,true));
        var other=new HareAlarm();
        assertTrue(other.begin(10,Stage.WATCH,Sense.SOUND,true));
        assertFalse(other.begin(11,null,Sense.NONE,false));
        assertTrue(other.begin(110,Stage.WATCH,Sense.SIGHT,true));
    }

    @Test void onlyTwoContactsAndAlwaysAtTheLeftRearFoot() {
        for(int i=-1;i<18;i++) assertEquals(i==3||i==7,HareAlarm.impact(i));
        var at=new Vec3(-13,65,17);
        for(int yaw=-180;yaw<=180;yaw+=15) {
            var foot=HareAlarm.foot(at,yaw).subtract(at).yRot((float)Math.toRadians(yaw));
            assertEquals(1,foot.x*16,.001);
            assertEquals(-1.5,foot.z*16,.001);
            assertTrue(foot.y>0&&foot.y<.05);
        }
    }
}
