package org.realisticworldgen.fabric.mob;

import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.planet.TermiteColonies;
import org.realisticworldgen.planet.TermiteMounds;

import java.util.Arrays;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MoundArrivalTests {
    // Small 847. Six sites near the end of the walk lack a workable wall.
    private static final double X=1242.4943593193962,Z=-688.4708736410215;
    private static final TermiteColonies.Colony COLONY=new TermiteColonies.Colony(7,1239,-702,94,50,1,0,1,5);
    private static final TermiteColonies.Colony EMPTY=new TermiteColonies.Colony(0,0,0,1,1,1,0,0,0);

    private static TermiteMounds.Mound mound(int seed,double x,double z) {
        return new TermiteMounds.Mound(x,z,105,5,1.9,0,0,1.3,.12,6,0,0,1,.5,seed,7,seed==7);
    }

    private static final TermiteMounds.Mound[] SITES={
        mound(7,1239.486,-701.926),mound(8,1206.046,-699.484),mound(9,1224.372,-689.741),
        mound(10,1232.920,-668.772),mound(11,1263.488,-702.340),mound(12,1263.580,-676.263),
        mound(13,1279.843,-684.511)
    };

    private static final MoundFinder.Source MAP=new MoundFinder.Source() {
        private int index(double coordinate,int size) {return (int)Math.floor(coordinate/size);}
        public TermiteColonies.Colony cachedCell(int x,int z) {
            int cell=TermiteColonies.COLONY_CELL;
            return index(COLONY.x(),cell)==x&&index(COLONY.z(),cell)==z?COLONY:EMPTY;
        }
        public TermiteMounds.Mound[] cachedTile(int x,int z) {
            int tile=TermiteMounds.TILE_SIZE;
            return Arrays.stream(SITES).filter(m->index(m.x(),tile)==x&&index(m.z(),tile)==z)
                    .toArray(TermiteMounds.Mound[]::new);
        }
        public TermiteColonies.Colony cell(int x,int z) {throw new AssertionError("Cold cell");}
        public TermiteMounds.Mound[] tile(int x,int z) {throw new AssertionError("Cold tile");}
    };

    private static final MoundFinder.Reader READER=m->m.seed()==7?MoundFinder.State.WHOLE:MoundFinder.State.WORKED;

    @Test void theLastNearbyWallIsCheckedWithinTheReadBudget() {
        var random=RandomSource.create(847);
        int misses=0;
        for(int i=0;i<512;i++) {
            var r=MoundFinder.look(MAP,READER,random,X,Z,0,0,null,new UUID(0,i),0);
            assertTrue(r.reads()<=3);
            if(r.pick()==null) misses++;
            else assertEquals(7,r.pick().mound().seed());
        }
        assertEquals(0,misses,"Misses within one walking leg");
    }

    @Test void aClaimOrAnExplicitSkipStillExcludesTheNearbyWall() {
        var random=RandomSource.create(847);
        var claims=new Spots.Claims();
        var owner=new UUID(0,1);
        assertNotNull(MoundFinder.look(MAP,READER,random,X,Z,0,0,claims,owner,0).pick());
        for(int i=0;i<32;i++) {
            assertNull(MoundFinder.look(MAP,READER,random,X,Z,0,0,claims,new UUID(0,i+2),1).pick());
            assertNull(MoundFinder.look(MAP,READER,random,X,Z,0,7,null,owner,1).pick());
        }
    }
}
