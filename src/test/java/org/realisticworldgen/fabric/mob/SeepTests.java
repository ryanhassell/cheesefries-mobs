package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class SeepTests {
    @Test void shallowGroundwaterUnderDryGroundOnly() {
        assertTrue(DigSeepGoal.shallow(false,84,80));
        assertTrue(DigSeepGoal.shallow(false,80,80));
        assertFalse(DigSeepGoal.shallow(false,84.01,80));
        assertFalse(DigSeepGoal.shallow(true,80,79));
        assertFalse(DigSeepGoal.shallow(false,80,81));
        assertFalse(DigSeepGoal.shallow(false,Double.NaN,81));
        assertFalse(DigSeepGoal.shallow(false,80,Double.NEGATIVE_INFINITY));
    }
    @Test void searchStaysWithinBudgetAndOffTheFeet() {
        var at=new BlockPos(100,55,-77);
        for(int seed=0;seed<100;seed++) {
            var reads=new AtomicInteger();
            assertNull(DigSeepGoal.findSpot(at,RandomSource.create(seed),(x,z)->{
                int r2=(x-100)*(x-100)+(z+77)*(z+77);
                assertTrue(r2>=4&&r2<=24*24);
                reads.incrementAndGet();
                return null;
            }));
            assertTrue(reads.get()>=16&&reads.get()<=64);
            var found=DigSeepGoal.findSpot(at,RandomSource.create(seed),(x,z)->new BlockPos(x,55,z));
            assertTrue(at.distSqr(found)>=5&&at.distSqr(found)<=13);
        }
    }
}
