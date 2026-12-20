package org.realisticworldgen.fabric.fauna;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GopherVisitTests {
    private static AABB player(Vec3 at) {
        return new AABB(-.3,0,-.3,.3,1.8,.3).move(at);
    }
    private static AABB visit(Vec3 at) {
        return new AABB(-.125,0,-.125,.125,.2,.125).move(at);
    }

    @Test void deepPlayersCannotRepeatedlyStockAnUncountedSurface() {
        var site=new Vec3(10,75,0);
        assertFalse(GopherWorks.inRange(player(Vec3.ZERO),Vec3.ZERO,site));
        var onBank=new Vec3(0,72,0);
        assertTrue(GopherWorks.inRange(player(onBank),onBank,site));
        assertTrue(player(onBank).inflate(32).intersects(visit(site)));
    }

    @Test void overlapProtectsAnExistingVisitEvenOutsideTheRequestersCount() {
        var site=new Vec3(20,0,0);
        var old=visit(new Vec3(55,0,0));
        var peer=new Vec3(50,0,0);
        assertFalse(player(Vec3.ZERO).inflate(32).intersects(old));
        assertTrue(GopherWorks.inRange(player(Vec3.ZERO),Vec3.ZERO,site));
        assertTrue(GopherWorks.fitsPeer(player(peer),peer,site,visit(site),watch->false));
        assertFalse(GopherWorks.fitsPeer(player(peer),peer,site,visit(site),old::intersects));
        var edge=new Vec3(52.4,0,0);
        assertFalse(GopherWorks.fitsPeer(player(edge),edge,site,visit(site),old::intersects));
        var far=new Vec3(53,0,0);
        assertTrue(GopherWorks.fitsPeer(player(far),far,site,visit(site),watch->fail("unrelated area scanned")));
    }

    @Test void keepSixBlocksClearForBothPlayers() {
        for(double x:new double[]{0,3,5.99,6,10}) {
            var site=new Vec3(x,0,0);
            assertEquals(x>=6,GopherWorks.inRange(player(Vec3.ZERO),Vec3.ZERO,site));
            assertEquals(x>=6,GopherWorks.fitsPeer(player(Vec3.ZERO),Vec3.ZERO,site,visit(site),watch->false));
        }
    }
}
