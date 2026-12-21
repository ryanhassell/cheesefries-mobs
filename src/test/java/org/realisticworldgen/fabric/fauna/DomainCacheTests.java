package org.realisticworldgen.fabric.fauna;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DomainCacheTests {
    @Test void successiveSpeciesShareOnlyTheCurrentColumnAndPlanet() {
        var cache=new DomainCache();
        Object a=new Object(),b=new Object();
        assertTrue(cache.holds(a,-1,-1,0,()->true));
        assertFalse(cache.holds(a,-1,-1,130,()->false));
        assertTrue(cache.holds(a,-1,-1,0,()->false));
        assertFalse(cache.holds(b,-1,-1,0,()->false));
        assertFalse(cache.holds(a,0,0,0,()->false));
        assertTrue(cache.holds(a,-1,-1,0,()->false));
        assertFalse(cache.holds(a,-1,-1,130,()->true));
        assertEquals(3,cache.size());
        cache.clear();
        assertFalse(cache.holds(a,-1,-1,0,()->false));
    }

    @Test void aRepeatedProbeRefreshesRecencyWithoutPinningAnEvictedColumn() {
        var cache=new DomainCache();
        Object planet=new Object();
        for(int i=0;i<DomainCache.MAX;i++)
            assertTrue(cache.holds(planet,i,i,0,()->true));
        assertTrue(cache.holds(planet,0,0,0,()->false));
        assertTrue(cache.holds(planet,0,0,1,()->true));
        assertTrue(cache.holds(planet,-1,-1,0,()->true));
        assertTrue(cache.holds(planet,0,0,1,()->false));
        assertFalse(cache.holds(planet,1,1,0,()->false));
        assertEquals(DomainCache.MAX,cache.size());
    }

    @Test void columnAndPlayerRememberBothOutcomesBeyondTheFirstWord() {
        var columns=new DomainCache();
        var near=new DomainCache.Near();
        Object planet=new Object();
        var calls=new AtomicInteger();
        near.begin(0,0,0);
        for(int pass=0;pass<2;pass++)for(int slot=0;slot<160;slot++) {
            boolean expected=slot%3==0;
            assertEquals(expected,columns.holds(planet,2,4,slot,()->{calls.incrementAndGet();return expected;}));
            assertEquals(expected,near.holds(slot,()->{calls.incrementAndGet();return expected;}));
        }
        assertEquals(320,calls.get());
        assertEquals(1,columns.size());
        assertTrue(near.begin(16,0,1));
        assertFalse(near.holds(129,()->false));
        assertTrue(columns.holds(planet,2,4,129,()->false));
        columns.clear();
        assertFalse(columns.holds(planet,2,4,129,()->false));
        assertThrows(IllegalArgumentException.class,()->columns.holds(planet,2,4,-1,()->true));
    }
}
