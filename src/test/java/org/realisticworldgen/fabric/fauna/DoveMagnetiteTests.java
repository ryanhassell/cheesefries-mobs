package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.planet.Deposit;
import org.realisticworldgen.planet.Deposits;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class DoveMagnetiteTests {
    // Each time-of-day rule loads a BirdFlock subclass and its entity serializers.
    @org.junit.jupiter.api.BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    static final DoveRoute.Leg LEG=new DoveRoute.Leg(new Vec3(-96,124,0),new Vec3(96,124,0));
    static final Vec3 NORTH=new Vec3(0,0,-1);
    static Deposit body(Deposits.Type type,double x,double z,double y) {
        return new Deposit(type,98,x,z,y,12,9,7,0,0,0,0,0,false,false,null);
    }

    @Test void theSameCommuteHasNoBreakWithoutShallowMagnetite() {
        var plain=DoveRoute.cross(LEG,NORTH,9,List.of(),(x,z)->fail("No terrain needed"));
        assertEquals(List.of(LEG.start(),LEG.finish()),plain.path());
        for(var type:Deposits.Type.values()) {
            var flight=DoveRoute.cross(LEG,NORTH,9,List.of(body(type,27,0,29)),(x,z)->100);
            assertEquals(type==Deposits.Type.SKARN_IRON,flight.confused(),type.toString());
            assertEquals(plain.path().getFirst(),flight.path().getFirst());
            assertEquals(plain.path().getLast(),flight.path().getLast());
        }
        var deep=body(Deposits.Type.SKARN_IRON,27,0,28.99);
        assertEquals(plain,DoveRoute.cross(LEG,NORTH,9,List.of(deep),(x,z)->100));
    }

    @Test void zoneOutsideTheTrackAndInsideStartDoNotPoint() {
        for(var d:List.of(body(Deposits.Type.SKARN_IRON,12,45,50),
                body(Deposits.Type.SKARN_IRON,141,0,50),body(Deposits.Type.SKARN_IRON,-96,0,50))) {
            var flight=DoveRoute.cross(LEG,NORTH,2,List.of(d),(x,z)->fail("Outside"));
            assertFalse(flight.confused());
        }
    }

    @Test void driftFollowsWindAndKeepsItsDistanceFromIron() {
        double sum=0;
        var body=body(Deposits.Type.SKARN_IRON,27,0,50);
        for(int seed=0;seed<8;seed++) {
            double a=seed*Math.PI/4;
            var wind=new Vec3(Math.cos(a),0,Math.sin(a));
            var flight=DoveRoute.cross(LEG,wind,seed,List.of(body),(x,z)->100);
            assertEquals(-17,flight.path().get(1).x,1e-8);
            assertEquals(9,flight.drift().dot(wind),1e-7);
            double offset=flight.centre().distanceTo(new Vec3(27,124,0));
            assertTrue(offset>12);
            sum+=offset;
            Vec3 last=flight.path().get(DoveRoute.ARC+1);
            assertEquals(0,last.subtract(flight.path().get(1)).subtract(flight.drift()).length(),1e-6);
            assertEquals(0,flight.path().getLast().z,1e-6);
            assertEquals(0,flight.path().get(flight.path().size()-2).z,1e-6);
        }
        assertTrue(sum/8>=20);
    }

    @Test void firstCrossingWinsEvenWhenTheDepositsArriveInReverseOrder() {
        var one=body(Deposits.Type.SKARN_IRON,-8,0,50);
        var two=body(Deposits.Type.SKARN_IRON,36,0,50);
        var ordered=DoveRoute.cross(LEG,Vec3.ZERO,4,List.of(one,two),(x,z)->100);
        assertEquals(ordered,DoveRoute.cross(LEG,Vec3.ZERO,4,List.of(two,one),(x,z)->100));
        assertEquals(new Vec3(9,0,0),ordered.drift());
        assertEquals(-52,ordered.path().get(1).x,1e-6);
    }

    @Test void dawnAndDuskStayInPhaseAfterSeveralDays() {
        assertTrue(RockDoveFlock.daytime(24000));
        assertTrue(RockDoveFlock.daytime(11599));
        assertFalse(RockDoveFlock.daytime(11600));
        assertFalse(RockDoveFlock.daytime(-1));
    }
}
