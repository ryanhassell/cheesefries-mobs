package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.HashSet;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.WildebeestCrossingGoal.*;

class WildebeestCrossingTests {
    @Test void strokePushesOffTheBankWithoutAcceleratingAnAlreadyFastSwimmer() {
        assertEquals(.035,stroke(0));
        assertEquals(.01,stroke(.14),1e-9);
        assertEquals(0,stroke(.28));
    }

    @Test void findsBothBanksEvenWhenHopEndsInWater() {
        var r=find(-6,0,3,0,(x,z)->x>=0&&x<12);
        assertNotNull(r);
        assertEquals(-1,r.bankX());
        assertEquals(12,r.farX());
        assertEquals(12,r.width()-1);
        var reverse=find(16,0,-4,0,(x,z)->x>=0&&x<12);
        assertEquals(12,reverse.bankX());
        assertEquals(-1,reverse.farX());
        assertEquals(13,reverse.width());
        assertNull(find(-6,0,-1,0,(x,z)->x>=0&&x<12));
        assertNull(find(-6,0,5,0,(x,z)->x>=0));
        assertNull(find(0,0,22,0,(x,z)->x<12));
        assertNull(find(2,1,2,1,(x,z)->fail("no scan for a stationary animal")));
    }

    @Test void sharedClockAllowsMillingThenReleasesFollowersEvenIfScoutIsLost() {
        var rng=RandomSource.create(847);
        for(int i=0;i<500;i++) {
            var wave=new Wave(new Reach(0,0,13,0,1,0),80,rng);
            assertTrue(wave.start>=180&&wave.start<=380);
            assertEquals(wave.start,wave.departure(true,0));
            assertEquals(wave.start+88,wave.departure(false,28));
            wave.enter(wave.start+10);
            wave.enter(wave.start+25);
            for(int delay=1;delay<=28;delay++)
                assertEquals(wave.start+10+delay,wave.departure(false,delay));
        }
    }

    @Test void fourteenAnimalsCanLineUpWithoutSharingAnEntry() {
        var env=new Spots.Env() {
            public double topY(BlockPos pos) {return pos.getY()+1;}
            public boolean openAt(double x,double y,double z) {return true;}
        };
        for(int seed=0;seed<40;seed++) {
            var claims=new Spots.Claims();
            var rng=RandomSource.create(seed);
            var cells=new HashSet<BlockPos>();
            for(int i=0;i<14;i++) {
                var id=new UUID(seed,i);
                var cell=bankCell(env,claims,id,BlockPos.ZERO,rng,
                        p->p.getY()==0&&p.getX()<=0&&p.getX()>=-3,0);
                assertNotNull(cell);
                assertTrue(cells.add(cell));
            }
            assertEquals(14,claims.size());
            assertEquals(0,claims.holders(cells.iterator().next(),BANK,null,Spots.CLAIM_TTL+1));
        }
    }
}
