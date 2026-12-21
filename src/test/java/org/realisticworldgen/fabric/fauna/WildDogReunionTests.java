package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WildDogReunionTests {
    private final Vec3 spot=new Vec3(-13.5,70,9.5);
    private final WildDogRally rally=new WildDogRally(spot,100);

    @Test void watchTheReturnBeforeGreeting() {
        Vec3 incoming=spot.add(8,0,0);
        assertFalse(rally.arrived(incoming));
        assertTrue(Double.isFinite(rally.rank(spot,incoming)));
        assertTrue(Double.isInfinite(rally.rank(spot,spot.add(8.01,0,0))));
        assertTrue(Double.isInfinite(rally.rank(spot,spot.add(0,1.01,0))));
        assertTrue(rally.arrived(spot.add(-2,0,0)));
        assertFalse(rally.arrived(spot.add(2.01,0,0)));
    }

    @Test void favourAnArrivedDogOverACloserStraggler() {
        Vec3 first=spot.add(1.9,0,0);
        assertTrue(rally.rank(first,spot.add(-1,0,0))<rally.rank(first,spot.add(2.1,0,0)));
        assertTrue(rally.rank(first,spot)<rally.rank(first,spot.add(-1,0,0)));
    }

    @Test void oneCallPerHuntIncludingLateArrivals() {
        assertTrue(rally.call(134));
        assertFalse(rally.call(134));
        assertFalse(rally.call(220));
        assertTrue(new WildDogRally(spot,100).call(234));
        assertFalse(new WildDogRally(spot,100).call(235));
    }
}
