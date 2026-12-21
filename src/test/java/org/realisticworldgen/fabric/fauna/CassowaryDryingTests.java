package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CassowaryDryingTests {
    private static final BlockPos WATER=new BlockPos(7,65,10);
    private static final BlockPos SHORE=WATER.offset(1,1,0);

    @Test void requiresContinuousWadingThenARecentLocalExit() {
        var coat=new CassowaryDrying();
        for(int i=0;i<7;i++)coat.observe(i,WATER);
        coat.observe(7,null);
        assertFalse(coat.nearBank(7,SHORE));
        for(int i=8;i<15;i++)coat.observe(i,WATER);
        assertFalse(coat.nearBank(15,SHORE));
        coat.observe(15,WATER);
        assertFalse(coat.nearBank(15,WATER));
        coat.observe(16,null);
        assertTrue(coat.nearBank(16,SHORE));
        assertFalse(coat.nearBank(16,WATER.above(2)));
        assertFalse(coat.nearBank(16,WATER.east(6)));
        assertTrue(coat.nearBank(115,SHORE));
        assertFalse(coat.nearBank(116,SHORE));
    }

    @Test void startingEvenAnInterruptedShakeSpendsTheWadeAndRequiresAFreshOne() {
        var coat=new CassowaryDrying();
        long start=1L<<35;
        for(long t=start-8;t<start;t++)coat.observe(t,WATER);
        assertTrue(coat.nearBank(start,SHORE));
        coat.begin(start);
        assertFalse(coat.nearBank(start+1,SHORE));
        for(long t=start+390;t<start+407;t++)coat.observe(t,WATER);
        assertFalse(coat.nearBank(start+407,SHORE));
        coat.observe(start+407,WATER);
        assertTrue(coat.nearBank(start+408,SHORE));
    }

    @Test void timeGapsAndReentryCannotReuseAnOldExit() {
        var coat=new CassowaryDrying();
        for(int i=0;i<7;i++)coat.observe(i,WATER);
        coat.observe(20,WATER);
        assertFalse(coat.nearBank(21,SHORE));
        for(int i=21;i<28;i++)coat.observe(i,WATER);
        coat.observe(28,null);
        assertTrue(coat.nearBank(28,SHORE));
        coat.observe(29,WATER.east(20));
        assertFalse(coat.nearBank(30,WATER.east(21)));
    }
}
