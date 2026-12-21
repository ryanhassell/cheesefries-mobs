package org.realisticworldgen.fabric.fauna;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.RockHyraxRest.Lip;

import static org.junit.jupiter.api.Assertions.*;

class RockHyraxShadeTests {
    private final BlockPos ledge=new BlockPos(-6,83,3),inside=ledge.west();
    private final Set<BlockPos> exposed=Set.of(ledge);
    private final Set<BlockPos> air=Set.of(ledge,ledge.above(),inside);
    private final Set<BlockPos> rocks=Set.of(ledge.below(),inside.below(),inside.above());

    @Test void middayDoesNotOverlapTheMorningBaskOrDuskSong() {
        for(int day:new int[]{-1,0,1,300}) {
            long start=day*24000L;
            for(int t:new int[]{0,3999,4000,4999,7500,12000,23999})assertFalse(RockHyraxRest.midday(start+t));
            for(int t:new int[]{5000,6000,7499})assertTrue(RockHyraxRest.midday(start+t));
        }
    }

    @Test void adultsTakeOneStepAndPupsOnlyPauseInPlace() {
        var lip=new Lip(inside,Direction.EAST);
        assertEquals(lip,Lip.find(ledge,false,rocks::contains,air::contains,exposed::contains));
        assertNull(Lip.find(ledge,true,rocks::contains,air::contains,exposed::contains));
        assertEquals(lip,Lip.find(inside,true,rocks::contains,air::contains,exposed::contains));
        assertNull(Lip.find(ledge.east(),false,rocks::contains,air::contains,exposed::contains));
        assertEquals(ledge,lip.edge());
    }

    @Test void bothFloorsTheRoofAndTheOpenSunlitEdgeAreRequiredThroughout() {
        var lip=new Lip(inside,Direction.EAST);
        assertTrue(lip.intact(rocks::contains,air::contains,exposed::contains));
        for(var p:rocks) {
            var changed=new HashSet<>(rocks);
            changed.remove(p);
            assertFalse(lip.intact(changed::contains,air::contains,exposed::contains));
        }
        for(var p:air) {
            var changed=new HashSet<>(air);
            changed.remove(p);
            assertFalse(lip.intact(rocks::contains,changed::contains,exposed::contains));
        }
        assertFalse(lip.intact(rocks::contains,air::contains,p->false));
    }

    @Test void neverQueriesSkyInAnUnavailableCell() {
        assertNull(Lip.find(inside,false,rocks::contains,inside::equals,p->fail("unloaded sky read")));
    }
}
