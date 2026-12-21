package org.realisticworldgen.fabric.fauna;

import java.util.List;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.PupfishRules.*;

class PupfishTerritoryTests {
    @Test void oneBoxAndNoRepeatedCentreOnTheRimAcrossChunkEdges() {
        int[] reads={0};
        int[] calls={0};
        var random=RandomSource.create(847);
        var spot=findSpot(-16.01,15.99,random,(x,z)->{
            reads[0]++;
            return x+z*.5;
        },()->{calls[0]++;return List.of();});
        assertNotNull(spot);
        assertEquals(Math.floor(spot.x())+.5*Math.floor(spot.z()),spot.bed());
        assertEquals(1,calls[0]);
        assertTrue(reads[0]>=3*SPOT_TRIES&&reads[0]<5*SPOT_TRIES);
        var control=RandomSource.create(847);
        for(int i=0;i<3*SPOT_TRIES;i++) control.nextDouble();
        assertEquals(control.nextLong(),random.nextLong());
    }

    @Test void dryColumnsIncludingFailedRimsDoNotCauseABoxSearch() {
        int[] reads={0};
        assertNull(findSpot(0,0,RandomSource.create(99),(x,z)->{
            reads[0]++;
            return (x+z)%2==0?22:Double.NaN;
        },()->fail("no complete patch")));
        assertTrue(reads[0]>SPOT_TRIES);
    }

    @Test void followingSearchObservesNewHoldersAndChangedBed() {
        var first=findSpot(0,0,RandomSource.create(42),(x,z)->20,List::of);
        assertNotNull(first);
        var second=findSpot(0,0,RandomSource.create(42),(x,z)->21,()->List.of(first));
        assertNotNull(second);
        assertEquals(21,second.bed());
        assertFalse(crowds(first.x(),first.z(),second.x(),second.z()));
    }

    @Test void spacingBoundaryAndFullPoolKeepRandomOrder() {
        var centre=new Spot(0,0,20);
        assertFalse(spokenFor(centre,List.of(new Spot(3,0,20))));
        assertTrue(spokenFor(centre,List.of(new Spot(2.99,0,21))));
        var occupied=new java.util.ArrayList<Spot>();
        for(int x=-6;x<=6;x+=3) for(int z=-6;z<=6;z+=3) occupied.add(new Spot(x,z,20));
        int[] calls={0};
        var random=RandomSource.create(99);
        assertNull(findSpot(0,0,random,(x,z)->20,()->{calls[0]++;return occupied;}));
        assertEquals(1,calls[0]);
        var control=RandomSource.create(99);
        for(int i=0;i<2*SPOT_TRIES;i++) control.nextDouble();
        assertEquals(control.nextLong(),random.nextLong());
    }
}
