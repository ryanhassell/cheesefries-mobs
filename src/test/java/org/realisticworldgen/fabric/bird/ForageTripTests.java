package org.realisticworldgen.fabric.bird;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.Spots;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ForageTripTests {
    private final RandomSource random=RandomSource.create(28);
    private final ForageTrips trips=new ForageTrips();
    private final Spots.Env shallow=new Spots.Env() {
        public double topY(BlockPos pos) {return pos.getY();}
        public boolean openAt(double x,double y,double z) {return true;}
    };

    @Test void aHungryBirdCanDiscoverWaterButOnlyMealsIncreaseTheScore() {
        var start=new BlockPos(34,62,89);
        assertNull(trips.firstArea(random,shallow,start,p->true,false));
        assertNull(trips.firstArea(random,shallow,start,p->false,true));
        assertTrue(trips.areas().isEmpty());
        var area=trips.firstArea(random,shallow,start,p->p.getY()==62,true);
        assertNotNull(area);
        var spot=trips.areas().getFirst();
        assertEquals(ForageTrips.SEED_SCORE,spot.score);
        trips.visited(random,area.centre(),false);
        assertTrue(spot.score<ForageTrips.SEED_SCORE);
        trips.visited(random,area.centre(),true);
        assertTrue(spot.score>ForageTrips.SEED_SCORE);
        assertTrue(new ForageTrips().areas().isEmpty());
    }

    @Test void theLeastProductiveOfThreeAreasIsForgotten() {
        for(int i=0;i<3;i++)trips.visited(random,new Vec3(i*40,60,0),true);
        var poor=new Vec3(40,60,0);
        trips.visited(random,poor,false);
        trips.visited(random,new Vec3(120,60,0),true);
        assertEquals(3,trips.areas().size());
        assertTrue(trips.areas().stream().noneMatch(m->m.area.contains(poor)));
        for(int i=0;i<100;i++){
            int full=ForageTrips.tripLength(random,false),parent=ForageTrips.tripLength(random,true);
            assertTrue(full>=400&&full<=1200);
            assertTrue(parent>=200&&parent<=600);
        }
    }

    @Test void aForagingCellIsExclusiveUntilReleased() {
        var a=new UUID(1,2);
        var b=new UUID(3,4);
        var claims=new Spots.Claims();
        var region=ForageTrips.areaAt(random,new Vec3(5,64,5));
        var cell=ForageTrips.cell(region,claims,a,random,p->true,120);
        assertNotNull(cell);
        assertFalse(claims.free(cell,ForageTrips.FORAGE,b,1,121));
        claims.release(cell,ForageTrips.FORAGE,a);
        assertTrue(claims.free(cell,ForageTrips.FORAGE,b,1,122));
    }
}
