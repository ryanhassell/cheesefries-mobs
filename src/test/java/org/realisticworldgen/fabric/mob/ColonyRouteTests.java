package org.realisticworldgen.fabric.mob;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.planet.TermiteColonies;
import org.realisticworldgen.planet.TermiteMounds;

import static org.junit.jupiter.api.Assertions.*;

class ColonyRouteTests {
    private static final class Cached implements MoundFinder.Source {
        private final TermiteColonies.Colony[] sites;
        int reads;
        Cached(TermiteColonies.Colony... sites) {this.sites=sites;}
        @Override public TermiteColonies.Colony cachedCell(int cx,int cz) {
            reads++;
            for(var c:sites)if(Math.floor(c.x()/TermiteColonies.COLONY_CELL)==cx&&Math.floor(c.z()/TermiteColonies.COLONY_CELL)==cz)return c;
            return null;
        }
        @Override public TermiteColonies.Colony cell(int cx,int cz) {throw new AssertionError("generated cell");}
        @Override public TermiteMounds.Mound[] cachedTile(int x,int z) {throw new AssertionError("read tile");}
        @Override public TermiteMounds.Mound[] tile(int x,int z) {throw new AssertionError("generated tile");}
    }

    private static TermiteColonies.Colony site(long id,double x) {
        return new TermiteColonies.Colony(id,x,0,150,90,1,0,1,4);
    }

    @Test void findsAColonyAcrossNegativeCellBoundaryWithoutLoadingAnything() {
        var c=site(1,-194);
        var map=new Cached(c);
        assertSame(c,ColonyRoute.nearest(map,.5,0,0));
        assertTrue(map.reads<=16);
    }

    @Test void prefersOtherColoniesAfterAMealButCanReturnToTheOnlyOne() {
        var recent=site(1,-105);
        var other=site(2,180);
        var map=new Cached(recent,other);
        assertSame(recent,ColonyRoute.nearest(map,0,0,0));
        assertSame(other,ColonyRoute.nearest(map,0,0,1));
        assertSame(recent,ColonyRoute.nearest(new Cached(recent),0,0,1));
    }

    @Test void stopsNearTheSiteAndIgnoresDistantColoniesAndEmptyCells() {
        assertNull(ColonyRoute.nearest(new Cached(site(1,12)),0,0,0));
        assertNull(ColonyRoute.nearest(new Cached(site(1,-340)),0,0,0));
        assertNull(ColonyRoute.nearest(new Cached(site(0,100)),0,0,0));
        assertNull(ColonyRoute.nearest(new Cached(),0,0,0));
    }
}
