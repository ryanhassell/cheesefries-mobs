package org.realisticworldgen.fabric.fauna;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/** MORE FAUNA MF-B19: the seeded bed patches. A bed is a place: the same seed gives the same patches every time, a
 *  different seed gives others, and about 15 to 35 percent of a stretch of river is bed.
 *
 *  Revert proofs: making {@code inBed} read an unseeded {@code java.util.Random} fails the same-seed test; setting
 *  {@code CHANCE} to .2 or to 1 fails the coverage band; making {@code inBed} read only its own cell (no neighbours) cuts the
 *  patches at the cell edge and fails the patches-not-specks test. */
class MusselBedsTests {
    private static final int SPAN=240;

    private static double coverage(long seed) {
        int in=0;
        for(int x=0;x<SPAN;x++) for(int z=0;z<SPAN;z++) if(MusselBeds.inBed(seed,x,z)) in++;
        return in/(double)(SPAN*SPAN);
    }

    @Test void theSameSeedGivesTheSamePatchesOnEveryVisit() {
        for(long seed:new long[]{847L,-5L,123456789L}) {
            var rng=new Random(seed);
            for(int i=0;i<500;i++) {
                int x=rng.nextInt(4000)-2000,z=rng.nextInt(4000)-2000;
                boolean first=MusselBeds.inBed(seed,x,z);
                for(int again=0;again<3;again++) assertEquals(first,MusselBeds.inBed(seed,x,z),"a bed moved at "+x+","+z);
            }
            // two sweeps of one square agree cell for cell
            for(int x=-60;x<60;x++) for(int z=-60;z<60;z++)
                assertEquals(MusselBeds.hasPatch(seed,Math.floorDiv(x,8),Math.floorDiv(z,8)),MusselBeds.hasPatch(seed,Math.floorDiv(x,8),Math.floorDiv(z,8)));
        }
    }

    @Test void aDifferentSeedGivesDifferentPatches() {
        int differ=0;
        for(int x=0;x<120;x++) for(int z=0;z<120;z++) if(MusselBeds.inBed(1L,x,z)!=MusselBeds.inBed(2L,x,z)) differ++;
        assertTrue(differ>1000,"two worlds share almost no bed: "+differ);
    }

    @Test void coverageIsFifteenToThirtyFivePercentAcrossSeeds() {
        for(long seed:new long[]{847L,1L,99L,-7L,31337L}) {
            double c=coverage(seed);
            assertTrue(c>=.15&&c<=.35,"seed "+seed+" coverage "+c);
        }
    }

    @Test void aBedIsAPatchOfTwoToThreeBlocksRadiusNotAScatter() {
        long seed=847L;
        for(int cx=-6;cx<6;cx++) for(int cz=-6;cz<6;cz++) {
            if(!MusselBeds.hasPatch(seed,cx,cz)) continue;
            double r=MusselBeds.radius(seed,cx,cz);
            assertTrue(r>=MusselBeds.RADIUS_MIN&&r<=MusselBeds.RADIUS_MAX,"radius "+r);
            int x=(int)Math.floor(MusselBeds.centreX(seed,cx,cz)),z=(int)Math.floor(MusselBeds.centreZ(seed,cx,cz));
            assertTrue(MusselBeds.inBed(seed,x,z),"the patch centre is bed at "+x+","+z);
        }
        int clumps=0,size=0;
        for(int x=0;x<64;x++) for(int z=0;z<64;z++) {
            if(!MusselBeds.inBed(seed,x,z)) continue;
            size++;
            // a bed column has a bed neighbour (a patch is at least 2 blocks across)
            if(MusselBeds.inBed(seed,x+1,z)||MusselBeds.inBed(seed,x-1,z)||MusselBeds.inBed(seed,x,z+1)||MusselBeds.inBed(seed,x,z-1)) clumps++;
        }
        assertTrue(size>0&&clumps>=size*.95,"patches, not specks: "+clumps+" of "+size);
    }

    @Test void aPatchCrossesACellEdgeWithoutACut() {
        // a column on each side of a cell edge, both inside one patch, must both read bed (the neighbours are read)
        long seed=847L;
        int found=0;
        for(int cx=-20;cx<20&&found<5;cx++) for(int cz=-20;cz<20&&found<5;cz++) {
            if(!MusselBeds.hasPatch(seed,cx,cz)) continue;
            double px=MusselBeds.centreX(seed,cx,cz),pz=MusselBeds.centreZ(seed,cx,cz),r=MusselBeds.radius(seed,cx,cz);
            double edge=(cx+1)*MusselBeds.CELL;
            if(Math.abs(px-edge)>r*.5) continue;                 // a patch whose middle is near the east edge of its cell
            int zz=(int)Math.floor(pz);
            int left=(int)Math.floor(edge)-1,right=(int)Math.floor(edge);
            if(Math.hypot(left+.5-px,zz+.5-pz)<=r*.8&&Math.hypot(right+.5-px,zz+.5-pz)<=r*.8) {
                assertTrue(MusselBeds.inBed(seed,left,zz)&&MusselBeds.inBed(seed,right,zz),"cut at the cell edge "+edge);
                found++;
            }
        }
        assertTrue(found>0,"the sweep found a patch on a cell edge");
    }
}
