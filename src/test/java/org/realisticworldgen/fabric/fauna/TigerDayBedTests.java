package org.realisticworldgen.fabric.fauna;

import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.LooseSpots;
import org.realisticworldgen.fabric.mob.Spots;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.TigerDayBed.Phase.*;

class TigerDayBedTests {
    private final BlockPos start=new BlockPos(2,70,3);
    private final UUID first=new UUID(1,1),second=new UUID(1,2);
    private final Spots.Claims claims=new Spots.Claims();
    private final RandomSource random=RandomSource.create(85);

    private TigerDayBed pick(UUID id,boolean cub,Predicate<BlockPos> clear,BlockPos... leaves) {
        return TigerDayBed.choose(start,cub,clear,Set.of(leaves)::contains,claims,id,random,500,30);
    }

    @Test void takesTheFreeCanopyAndLeavesTheScratchingTreeAlone() {
        var near=start.north(2);
        var far=start.east(4);
        assertTrue(claims.claim(near,LooseSpots.BED,first,1,500));
        assertTrue(claims.claim(far,LooseSpots.TRUNK,second,1,500));
        var bed=pick(second,false,p->true,near,far);
        assertEquals(far,bed.cell);
        assertTrue(bed.covered);
        assertFalse(claims.free(far,LooseSpots.BED,first,1,500));
        claims.release(far,LooseSpots.BED,second);
        assertTrue(claims.free(far,LooseSpots.BED,first,1,500));
        assertFalse(claims.free(far,LooseSpots.TRUNK,first,1,500));
    }

    @Test void cubDoesNotLeaveAndAnOccupiedCellIsNeverShared() {
        var cub=pick(first,true,p->true,start.west());
        assertEquals(start,cub.cell);
        assertFalse(cub.covered);
        assertNull(pick(second,true,p->true,start.west()));
        assertEquals(start.west(),pick(second,false,p->true,start.west()).cell);
    }

    @Test void noSearchingPastAnObstacleOrOutsideTheFourShortRays() {
        var barrier=start.north();
        var bed=pick(first,false,p->{
            assertTrue(p.distManhattan(start)<=4);
            assertTrue(p.getZ()>=barrier.getZ());
            return !p.equals(barrier);
        },start.north(2),start.south(5),start.east().north());
        assertEquals(start,bed.cell);
        assertFalse(bed.covered);
        assertNull(pick(second,false,p->false,start));
    }

    @Test void displacedOrMissingBedEndsTheVisit() {
        var bed=pick(first,false,p->true,start.south(3));
        assertTrue(bed.clearFrom(start.south(),p->true,bed.cell::equals));
        assertFalse(bed.clearFrom(start,p->!p.equals(start.south(2)),p->true));
        assertFalse(bed.clearFrom(start,p->true,p->false));
        assertFalse(bed.clearFrom(start.above(),p->true,p->true));
        assertFalse(bed.clearFrom(start.west(),p->true,p->true));
        assertEquals(APPROACH,bed.advance(32,true,false));
        assertEquals(REST,bed.advance(42,true,true));
        assertEquals(END,bed.advance(43,true,false));
    }

    @Test void onlyArrivalStartsTheSleepClockAndTheWalkIsBounded() {
        var bed=pick(first,false,p->true,start.east(3));
        assertEquals(APPROACH,bed.advance(109,true,false));
        assertEquals(REST,bed.advance(109,true,true));
        assertEquals(REST,bed.advance(209,true,true));
        assertEquals(SLEEP,bed.advance(210,true,true));
        assertEquals(SLEEP,bed.advance(1408,true,true));
        assertEquals(END,bed.advance(1409,true,true));
        var slow=pick(second,false,p->true,start.north());
        assertEquals(END,slow.advance(110,true,false));
    }

    @Test void disturbanceEndsBothApproachAndSleep() {
        var walking=pick(first,false,p->true,start.west(2));
        assertEquals(END,walking.advance(35,false,false));
        var home=pick(second,false,p->true,start,start.north());
        assertEquals(start,home.cell);
        assertEquals(REST,home.advance(30,true,true));
        assertEquals(SLEEP,home.advance(135,true,true));
        assertEquals(END,home.advance(136,false,true));
    }
}
