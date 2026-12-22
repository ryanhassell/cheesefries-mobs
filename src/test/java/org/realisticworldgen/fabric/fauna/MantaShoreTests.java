package org.realisticworldgen.fabric.fauna;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MantaShoreTests {
    private static final class Sea implements MantaRay.Shore.Chunks {
        final Set<BlockPos> water=new HashSet<>();
        int lookups,reads;
        boolean westOnly;

        @Override public MantaRay.Shore.Water loaded(int x,int z) {
            lookups++;
            if(westOnly&&(x!=-1||z!=-1)) return null;
            return p->{
                assertEquals(x,p.getX()>>4);
                assertEquals(z,p.getZ()>>4);
                reads++;
                return water.contains(p);
            };
        }
    }

    @Test void aDryCornerCachesTheMissEvenOnAnOldWorldClock() {
        var sea=new Sea();
        sea.westOnly=true;
        var shore=new MantaRay.Shore(sea);
        var here=new BlockPos(-1,64,-1);
        long start=1L<<31;
        for(int i=0;i<20;i++)assertNull(shore.target(here,start+i,i%8==0));
        assertEquals(4,sea.lookups);
        assertEquals(9*9*4,sea.reads);
        sea.water.add(here.west());
        assertNull(shore.target(here,start+20,false));
        assertEquals(8,sea.lookups);
        assertEquals(here.west(),shore.target(here,start+24,true));
    }

    @Test void unloadedWaterLosesToALoadedPoolAndReappearsOnTheNextScan() {
        var sea=new Sea();
        var here=new BlockPos(-1,64,-1);
        sea.water.add(here.east());
        sea.water.add(here.north(4));
        sea.westOnly=true;
        var shore=new MantaRay.Shore(sea);
        assertEquals(here.north(4),shore.target(here,0,true));
        sea.westOnly=false;
        assertEquals(here.east(),shore.target(here,24,true));
        sea.westOnly=true;
        int reads=sea.reads;
        assertNull(shore.target(here,32,true));
        assertEquals(reads,sea.reads,"no read or full rescan on unload");
        assertEquals(here.north(4),shore.target(here,48,true));
    }

    @Test void everyHopRechecksTheCachedPositionWithinTheOriginalSearchBox() {
        var sea=new Sea();
        var here=new BlockPos(15,64,15);
        sea.water.add(here.east(2));
        var shore=new MantaRay.Shore(sea);
        assertEquals(here.east(2),shore.target(here,0,true));
        sea.water.clear();
        int reads=sea.reads;
        assertNull(shore.target(here,8,true));
        assertEquals(reads+1,sea.reads);
        sea.water.add(here.east(2));
        assertEquals(here.east(2),shore.target(here,24,true));
        int calls=sea.lookups;
        assertNull(shore.target(here.north(100),32,true));
        assertEquals(calls,sea.lookups,"never query the old destination after teleport");
    }

    @Test void theSearchRetainsItsHeightLimitsAndTieOrderAcrossSignedChunkEdges() {
        for(int x=-16;x<16;x++)for(int z=-16;z<16;z++) {
            var here=new BlockPos(x,64,z);
            var sea=new Sea();
            sea.water.add(here.above(2));
            sea.water.add(here.below(3));
            sea.water.add(here.west(9));
            sea.water.add(here.east(8).below(2));
            sea.water.add(here.west(8).below(2));
            var shore=new MantaRay.Shore(sea);
            assertEquals(here.west(8).below(2),shore.target(here,0,true));
            assertEquals(4,sea.lookups);
        }
    }
}
