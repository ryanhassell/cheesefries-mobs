package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.WildebeestCrossingGoal.*;

class WildebeestDepartureTests {
    private static final BlockPos BANK=new BlockPos(-16,70,15);

    @Test void aDryDepartureRequiresArrivalAtTheClaimedCell() {
        var feet=Vec3.atBottomCenterOf(BANK);
        assertTrue(atBank(BANK,feet));
        assertTrue(atBank(BANK,feet.add(1,0,0)));
        assertTrue(atBank(BANK,feet.add(0,0,-1)));
        assertFalse(atBank(BANK,feet.add(-6,0,0)));
        assertFalse(atBank(BANK,feet.add(0,-2,0)));
    }

    @Test void theEdgeOfTheCallingRadiusCountsAsArrival() {
        var edge=Vec3.atCenterOf(BANK).add(1,0,1);
        assertTrue(atBank(BANK,edge));
        assertFalse(atBank(BANK,edge.add(.001,0,0)));
    }

    @Test void aFullSpanAndRunOutFitButRelocationsExpireThePlan() {
        assertTrue(inReach(BANK,BANK.east(MAX_SPAN).north(7)));
        assertTrue(inReach(BANK,BANK.west(MAX_SPAN+16)));
        assertFalse(inReach(BANK,BANK.west(MAX_SPAN+17)));
        assertFalse(inReach(BANK,BANK.south(5000)));
        assertFalse(inReach(BANK,BANK.below(100)));
    }
}
