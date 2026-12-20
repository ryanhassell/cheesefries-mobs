package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.HedgehogShoulder;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class HedgehogCompanionTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void onlyVisibleGroundSpinesTouchActualFeet() {
        var animal=new AABB(-.225,64,-.225,.225,64.35,.225);
        var feet=new AABB(-.3,64,-.3,.3,65.8,.3);
        assertTrue(Hedgehog.touchesSpines(true,1,false,true,animal,feet));
        assertTrue(Hedgehog.touchesSpines(true,Hedgehog.PEEK,false,true,animal,feet.move(.5,0,0)));
        assertFalse(Hedgehog.touchesSpines(true,.3F,false,true,animal,feet));
        assertFalse(Hedgehog.touchesSpines(false,1,false,true,animal,feet));
        assertFalse(Hedgehog.touchesSpines(true,1,true,true,animal,feet));
        assertFalse(Hedgehog.touchesSpines(true,1,false,false,animal,feet));
        assertFalse(Hedgehog.touchesSpines(true,1,false,true,animal,feet.move(.6,0,0)));
        assertFalse(Hedgehog.touchesSpines(true,1,false,true,animal,feet.move(0,0,-.6)));
        assertFalse(Hedgehog.touchesSpines(true,1,false,true,animal,feet.move(0,1,0)));
        assertFalse(Hedgehog.touchesSpines(true,1,false,true,animal,feet.move(0,-1,0)));
    }

    @Test void onePrickPerContactAndSeparateCooldownsForEachPlayer() {
        var contacts=new Hedgehog.StepContacts();
        var a=new UUID(1,1);
        var b=new UUID(2,2);
        assertTrue(contacts.touch(a,0));
        assertTrue(contacts.touch(b,0));
        for(int tick=1;tick<=80;tick++) assertFalse(contacts.touch(a,tick));
        assertTrue(contacts.touch(b,80));
        assertFalse(contacts.touch(a,99));
        assertTrue(contacts.touch(b,100));
        assertTrue(contacts.touch(a,119));
        assertEquals(1F,Hedgehog.THORNS_DAMAGE);
    }

    @Test void aPetThatCanCatchUpStillOccupiesTheSeat() {
        assertTrue(HedgehogShoulder.inRange(5*5+1.36*1.36));
        assertTrue(HedgehogShoulder.inRange(8*8));
        assertFalse(HedgehogShoulder.inRange(8*8+.01));
    }

    @Test void theSeatStaysOnThePlayersRightThroughTurnsAndScaling() {
        var south=HedgehogShoulder.offset(0,1,false);
        var west=HedgehogShoulder.offset(90,1,false);
        var north=HedgehogShoulder.offset(180,1,false);
        assertEquals(-.4,south.x,.0001);
        assertEquals(1.36,south.y,.0001);
        assertEquals(-.4,west.z,.0001);
        assertEquals(.4,north.x,.0001);
        assertEquals(.53,HedgehogShoulder.offset(0,.5F,true).y,.0001);
    }
}
