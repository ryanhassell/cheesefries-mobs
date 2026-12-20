package org.realisticworldgen.fabric.fauna;

import net.minecraft.util.Mth;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ButterflyFlightTests {
    @Test void firstTrackingAndDuplicateAlarmsDoNotReplayTakeoff() {
        var rest=new ButterflyCloud.Flight();
        var flying=new ButterflyCloud.Flight();
        rest.tick(false,0);
        flying.tick(true,90);
        for(int i=0;i<40;i++) {
            assertEquals(0,rest.height(.5F));
            assertEquals(1,flying.height(.5F));
            flying.tick(true,90);
        }
        assertEquals(90,flying.direction(.75F));
    }

    @Test void landingIsLongerAndAnInterruptedLandingReversesInPlace() {
        var flight=new ButterflyCloud.Flight();
        flight.tick(false,170);
        float h=0;
        for(int i=1;i<=14;i++) {
            flight.tick(true,170);
            assertEquals(h,flight.height(0));
            assertEquals((h+flight.height(1))/2,flight.height(.5F),1e-5);
            h=flight.height(1);
            assertEquals(i/14F,h,1e-5);
        }
        for(int i=0;i<12;i++)flight.tick(false,170);
        float halfway=flight.height(1);
        assertEquals(.5F,halfway,1e-5);
        flight.tick(true,-10);
        assertEquals(halfway,flight.height(0));
        assertTrue(flight.height(1)>halfway);
        assertEquals(8,Mth.degreesDifferenceAbs(170,flight.direction(1)),.001);
        for(int i=0;i<14;i++)flight.tick(true,-10);
        assertEquals(1,flight.height(1));
        for(int i=0;i<24;i++)flight.tick(false,-10);
        assertEquals(0,flight.height(1),1e-5);
    }

    @Test void trackingCrossesNorthByTheShortArc() {
        var flight=new ButterflyCloud.Flight();
        flight.tick(true,179);
        flight.tick(true,-179);
        assertEquals(1,Mth.degreesDifferenceAbs(179,flight.direction(.5F)),.001);
    }

    @Test void aDueSouthAlarmAcceptsEitherSignOfZero() {
        var flight=new ButterflyCloud.Flight();
        flight.tick(true,0F);
        flight.tick(true,-0F);
        flight.tick(true,0F);
        assertEquals(0,flight.direction(1),.001);
    }
}
