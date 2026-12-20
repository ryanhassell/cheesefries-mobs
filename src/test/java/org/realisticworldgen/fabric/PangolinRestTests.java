package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.PangolinRestGoal.*;

class PangolinRestTests {
    private static final BlockPos ROOM=new BlockPos(15,64,-16);

    @Test void walksAcrossAnOpenBankThenThroughTheThreeDugCells() {
        for(var out:Direction.Plane.HORIZONTAL) {
            var feet=ROOM.relative(out,5).relative(out.getClockWise(),2);
            assertEquals(out,entrance(ROOM,feet));
            var seen=new HashSet<BlockPos>();
            assertTrue(clear(ROOM,feet,out,p->seen.add(p.immutable())));
            assertEquals(8,seen.size());
            for(int d=0;d<=5;d++) assertTrue(seen.contains(ROOM.relative(out,d)));
            assertTrue(seen.contains(feet));
            assertTrue(seen.contains(feet.relative(out.getCounterClockWise())));
            for(var blocked:seen) assertFalse(clear(ROOM,feet,out,p->!blocked.equals(p)));
        }
    }

    @Test void checksTheMouthEvenAfterPassingIt() {
        var feet=ROOM.west();
        var seen=new HashSet<BlockPos>();
        assertTrue(clear(ROOM,feet,Direction.WEST,p->seen.add(p.immutable())));
        assertEquals(Set.of(ROOM,feet,ROOM.west(2)),seen);
        assertFalse(clear(ROOM,feet,Direction.WEST,p->!p.equals(ROOM.west(2))));
    }

    @Test void neverLooksThroughCornersAcrossFloorsOrBeyondTheLocalBank() {
        assertNull(entrance(null,ROOM));
        for(var bad:new BlockPos[]{ROOM,ROOM.north().above(),ROOM.east().below(),ROOM.south(6),
                ROOM.west(2).north(),ROOM.east(3).south(3),ROOM.west(5).south(3)}) {
            assertNull(entrance(ROOM,bad));
            assertFalse(clear(ROOM,bad,Direction.SOUTH,p->fail("invalid route read terrain")));
        }
        assertFalse(clear(ROOM,ROOM.east(3),Direction.WEST,p->fail("pushed across the bank")));
    }
}
