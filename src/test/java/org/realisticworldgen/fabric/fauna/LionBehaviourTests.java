package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.HashSet;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.FoodWeb.*;

class LionBehaviourTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void huntingWindowAndSatiety() {
        assertTrue(Lion.daylight(11999));
        assertFalse(Lion.daylight(12000));
        assertTrue(Lion.dusk(36000));
        assertFalse(Lion.dusk(37200));
        assertFalse(LionHunt.sated(0,-1));
        assertTrue(LionHunt.sated(48009,10));
        assertFalse(LionHunt.sated(48010,10));
        for(int mask=0;mask<16;mask++)
            assertEquals(mask==8,LionHunt.eligible((mask&1)!=0,(mask&2)!=0,(mask&4)!=0,(mask&8)!=0));
    }
    @Test void preySizeAndDietAreBothRequired() {
        assertTrue(fits(LION,WILDEBEEST,1));
        assertTrue(fits(LION,OSTRICH,1));
        assertTrue(fits(LION,GIRAFFE,.5));
        assertFalse(fits(LION,GIRAFFE,1));
        assertFalse(eats(LION,"player"));
        assertFalse(eats(LION,LION));
    }
    @Test void aWarningPrecedesTheSingleResponse() {
        for(int mask=0;mask<16;mask++)
            assertEquals(mask==0,LionDefence.fair((mask&1)!=0,(mask&2)!=0,(mask&4)!=0,(mask&8)!=0));
        assertFalse(LionDefence.warned(false,19,1));
        assertTrue(LionDefence.warned(false,20,2.99));
        assertFalse(LionDefence.warned(false,59,3));
        assertTrue(LionDefence.warned(false,60,6));
        assertFalse(LionDefence.warned(false,61,6.1));
        assertFalse(LionDefence.warned(true,11,1));
        assertTrue(LionDefence.warned(true,12,1));
    }
    @Test void flankersClaimSeparatePlacesInTheRing() {
        var env=new Spots.Env() {
            public double topY(BlockPos p) {return p.getY();}
            public boolean openAt(double x,double y,double z) {return true;}
        };
        var centre=new BlockPos(40,64,-12);
        for(int seed=1;seed<=12;seed++) {
            var claims=new Spots.Claims();
            var cells=new HashSet<BlockPos>();
            for(int i=1;i<=5;i++) {
                var who=new UUID(seed,i);
                var rng=RandomSource.create(seed*100+i);
                BlockPos p=null;
                for(int attempt=0;p==null&&attempt<10;attempt++)
                    p=LionHunt.flankCell(env,claims,who,centre,1.58,rng,c->c.getY()==64,attempt*20L);
                assertNotNull(p);
                assertTrue(cells.add(p));
                assertTrue(p.distSqr(centre)>=64&&p.distSqr(centre)<=144);
            }
        }
    }
    @Test void everyMemberGetsASeparatePlace() {
        var fall=new BlockPos(0,64,0);
        for(int seed=0;seed<64;seed++) {
            var claims=new Spots.Claims();
            var seats=new HashSet<BlockPos>();
            for(int i=1;i<=5;i++) {
                var seat=LionHunt.seat(claims,new UUID(seed,i),fall,RandomSource.create(seed*100+i),p->p.getY()==64,0);
                assertNotNull(seat);
                assertNotEquals(fall,seat);
                assertTrue(seats.add(seat));
            }
        }
    }
}
