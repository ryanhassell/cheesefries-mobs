package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.Spots;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.HippoTripGoal.Trip.*;

class HippoTripTests {
    private static final BlockPos DESTINATION=new BlockPos(-16,70,15);

    private static final class River implements HippoTripGoal.World,Spots.Env {
        boolean loaded=true,bank,grass;
        double depth;
        int reads;

        @Override public Spots.Env env() {return this;}
        @Override public boolean loaded(BlockPos p) {assertEquals(DESTINATION,p);return loaded;}
        @Override public double topY(BlockPos pos) {throw new AssertionError("new approach");}
        @Override public boolean openAt(double x,double y,double z) {throw new AssertionError("new search");}
        @Override public double bedDepth(BlockPos p) {read(p);return depth;}
        @Override public boolean bank(BlockPos p) {read(p);return bank;}
        @Override public boolean grass(BlockPos p) {read(p);return grass;}

        private void read(BlockPos p) {
            assertTrue(loaded,"unloaded cell read");
            assertEquals(DESTINATION,p);
            reads++;
        }

        boolean usable(HippoTripGoal.Trip trip) {return HippoTripGoal.usable(this,trip,DESTINATION);}
    }

    @Test void arrivalRequiresTheSameHabitatAsSelection() {
        var river=new River();
        river.depth=HippoTripGoal.POOL_MIN;
        assertTrue(river.usable(IN));
        river.depth=HippoTripGoal.POOL_MAX;
        assertTrue(river.usable(IN));
        river.depth+=.01;
        assertFalse(river.usable(IN));
        river.depth=0;
        river.bank=true;
        assertFalse(river.usable(IN),"pool drained");
        assertTrue(river.usable(OUT));
        river.depth=HippoTripGoal.POOL_IDEAL;
        river.bank=false;
        assertFalse(river.usable(OUT),"bank flooded");
        assertTrue(river.usable(IN));
        river.depth=0;
        river.grass=true;
        assertTrue(river.usable(GRAZE));
        river.grass=false;
        river.bank=true;
        assertFalse(river.usable(GRAZE),"bare bank");
        assertEquals(9,river.reads);
    }

    @Test void unloadedTargetsAreRejectedWithoutAnEnvironmentalRead() {
        var river=new River();
        river.loaded=false;
        river.depth=HippoTripGoal.POOL_IDEAL;
        river.bank=river.grass=true;
        for(var trip:HippoTripGoal.Trip.values())assertFalse(river.usable(trip));
        assertEquals(0,river.reads);
    }
}
