package org.realisticworldgen.fabric.mob;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class LandStockBudgetTests {
    @Test void distantHabitatCannotExceedOneLooksBudget() {
        var cache=new LandStock.DomainCache();
        var rows=LandStock.rows();
        var visited=new HashSet<String>();
        int[] calls={0};
        LandStock.DomainCache.Field empty=(r,x,z)->{
            assertTrue(visited.add(r.name()+":"+x+":"+z));
            calls[0]++;
            return false;
        };
        cache.refresh(rows,0,0,0,empty);
        int size=(int)rows.stream().filter(LandStock::live).count();
        assertTrue(calls[0]<=StockBudget.DOMAIN_CALLS_PER_LOOK);
        for(var row:rows)if(LandStock.live(row))assertTrue(visited.contains(row.name()+":0:0"));
        for(int n=0;n<5;n++) {
            calls[0]=0;
            cache.advance(rows,empty);
            assertTrue(calls[0]<=StockBudget.DOMAIN_CALLS_PER_LOOK);
        }
        assertEquals(5*size,visited.size());
        assertFalse(cache.any());
        assertEquals(0,calls[0]);
        System.out.println("LAND_CACHE live="+size+" calls="+visited.size()+" max="+StockBudget.DOMAIN_CALLS_PER_LOOK);
    }
    @Test void countNestedReadsAndShortCircuitsSeparatelyFromCallbacks() {
        var row=LandStock.rows().stream().filter(r->r.name().equals("elephant")).findFirst().orElseThrow();
        long[] reads={0};
        var probe=new StockBudget.CountingLook(()->reads[0]);
        probe.habitat=(r,p)->{reads[0]+=17;return false;};
        assertFalse(probe.cacheDomain(row,0,0));
        assertEquals(1,probe.cacheCalls);
        assertEquals(17,probe.cacheReads);
        probe.habitat=(r,p)->{reads[0]+=1;return true;};
        assertTrue(probe.domain(row,0,0));
        assertEquals(1,probe.candidateReads);
        assertEquals(17,probe.cacheReads);
        probe.reset();
        assertEquals(0,probe.cacheCalls+probe.candidateCalls+probe.cacheReads+probe.candidateReads);
    }
    @Test void crayfishMeasuresActualReadsAndKeepsSyntheticProbeCosts() {
        long[] reads={0};
        var measured=new StockBudget.CountingLook(()->reads[0]);
        measured.column=p->{reads[0]+=17;return false;};
        assertFalse(measured.domain(4,7));
        assertEquals(17,measured.candidateReads);
        measured.column=p->true;
        assertTrue(measured.domain(4,7));
        assertEquals(2,measured.candidateCalls);
        assertEquals(17,measured.candidateReads);
        assertEquals(0,measured.cacheReads);
        var synthetic=new StockBudget.CountingLook();
        assertTrue(synthetic.domain(4,7));
        assertEquals(1,synthetic.candidateReads);
    }

    @Test void localMatchesShortCircuitAndMovingResets() {
        var cache=new LandStock.DomainCache();
        var rows=LandStock.rows();
        int[] calls={0};
        cache.refresh(rows,-1,-1,0,(row,x,z)->{calls[0]++;return true;});
        assertEquals(rows.stream().filter(LandStock::live).count(),calls[0]);
        assertTrue(cache.any());
        assertTrue(cache.stale(0,0,1));
        cache.refresh(rows,0,0,1,(row,x,z)->false);
        assertFalse(cache.any());
        assertFalse(cache.stale(2,2,LandStock.DOMAIN_EVERY));
        assertTrue(cache.stale(2,2,LandStock.DOMAIN_EVERY+1));
    }
    @Test void completeSweepFindsEveryCardinalNeighbour() {
        var rows=LandStock.rows();
        var cache=new LandStock.DomainCache();
        LandStock.DomainCache.Field east=(row,x,z)->x==77+LandStock.SAMPLE_OFFSET&&z==-14;
        for(int cycle=0;cycle<4;cycle++) {
            cache.refresh(rows,77,-14,cycle*LandStock.DOMAIN_EVERY,east);
            for(int i=1;i<5;i++)cache.advance(rows,east);
            for(int i=0;i<rows.size();i++)assertEquals(LandStock.live(rows.get(i)),cache.eligible()[i]);
        }
    }
}
