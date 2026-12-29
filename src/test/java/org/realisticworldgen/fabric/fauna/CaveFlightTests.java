package org.realisticworldgen.fabric.fauna;

import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class CaveFlightTests {
    private static ColonyRoutes.Hall hall(double sky,double light,double wind) {
        return new ColonyRoutes.Hall(1,2,Vec3.ZERO,8,.42,wind,.47,.25,20,sky,light);
    }
    @Test void distinctHalls() {
        assertTrue(hall(84,15,.24).bat());
        assertFalse(hall(84,15,.24).deep());
        assertTrue(hall(85,15,.24).deep());
        assertFalse(hall(85,15,.24).bat());
        assertFalse(hall(84,15,.25).bat());
        assertFalse(hall(84,14,.24).bat());
        assertFalse(hall(85,14,.24).deep());
        assertFalse(hall(Double.POSITIVE_INFINITY,15,.24).deep());
    }
    @Test void connectedDailyFlight() {
        for(var kind:ColonyRoutes.Kind.values()) {
            boolean bats=kind==ColonyRoutes.Kind.BATS;
            var route=new ColonyRoutes.Route(kind,hall(bats?67:117,25,.11),null,
                    List.of(Vec3.ZERO,new Vec3(120,0,0),new Vec3(120,30,0)));
            var path=new CaveFlight.Path(route);
            assertEquals(150,path.length());
            int spiral=0,out=0,back=0;
            for(int tick=0;tick<24000;tick++) {
                var sample=path.at(tick);
                if(!sample.equals(path.at(tick-24000)))fail("day wrap "+tick);
                if(sample.at().distanceTo(path.at(tick-1).at())>.5)fail("jump "+tick);
                switch(sample.phase()) {
                    case SPIRAL -> {
                        assertTrue(bats&&tick>=12000&&tick<13000);
                        assertEquals(route.mouth(),sample.at());
                        spiral++;
                    }
                    case OUT -> {
                        assertTrue(bats?tick>=12000&&tick<13000:tick>=13500&&tick<14500);
                        out++;
                    }
                    case RETURN -> back++;
                    case ROOST -> assertEquals(route.home(),sample.at());
                    case AWAY -> assertEquals(route.mouth(),sample.at());
                }
            }
            assertEquals(1000,back);
            assertEquals(1000,out+spiral);
            assertTrue(bats?spiral>=600:spiral==0);
        }
    }

    @Test void onlyAnObservedExitStartsTheClimb() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var stream=BirdFlock.Mode.STREAM;
        var spiral=BirdFlock.Mode.FEED;
        assertEquals(-1,CaveColony.trackExit(spiral,1,-1));
        int start=-1;
        for(int tick=31;tick<=72;tick++)start=CaveColony.trackExit(stream,tick,start);
        for(int tick=73;tick<680;tick++) {
            start=CaveColony.trackExit(spiral,tick,start);
            assertEquals(73,start);
        }
        assertEquals(-1,CaveColony.trackExit(BirdFlock.Mode.WHEEL,680,start));
        assertEquals(-1,CaveColony.trackExit(BirdFlock.Mode.ROOST,680,start));
    }
}
