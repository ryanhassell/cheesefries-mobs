package org.realisticworldgen.fabric.mob;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.function.BiPredicate;

import static org.junit.jupiter.api.Assertions.*;

class DigBurrowEdgeTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** A single clay tunnel with a stone roof and side walls. Only the front is open. */
    private static DigBurrowGoal.Plan plan(BlockPos mouth,Direction into,DigBurrowGoal.Shape shape,
                                           BiPredicate<Integer,Integer> available) {
        var front=mouth.relative(into.getOpposite());
        var cells=shape.cells(mouth,into);
        return DigBurrowGoal.plan(p->{
            assertTrue(available.test(p.getX(),p.getZ()),()->"unavailable read at "+p);
            if(p.equals(front))return Blocks.AIR.defaultBlockState();
            return (cells.contains(p)?Blocks.CLAY:Blocks.STONE).defaultBlockState();
        },available,front,shape,s->s.is(Blocks.CLAY),1);
    }

    @Test void entranceDoesNotPermitAnUnloadedTunnelOrChamber() {
        for(var shape:DigBurrowGoal.Shape.values()) {
            for(int x:new int[]{14,15})
                assertNull(plan(new BlockPos(x,65,8),Direction.EAST,shape,(a,b)->a<16));
            assertNull(plan(new BlockPos(8,65,0),Direction.NORTH,shape,(a,b)->b>=0));
        }
    }

    @Test void eastEdgeDoesNotReadTheUnloadedStandingSpace() {
        // The west-facing candidate has an unloaded front at x=0. Its search origin is west of the mouth.
        var mouth=new BlockPos(-1,65,8);
        var found=DigBurrowGoal.plan(p->{
            assertTrue(p.getX()<0);
            return (p.equals(mouth)?Blocks.CLAY:Blocks.STONE).defaultBlockState();
        },(x,z)->x<0,mouth.west(),DigBurrowGoal.Shape.PANGOLIN,s->s.is(Blocks.CLAY),1);
        assertNull(found);
    }

    @Test void aardvarkChecksSideWallsAndFarEndBeforeReading() {
        assertNull(plan(new BlockPos(13,65,8),Direction.EAST,DigBurrowGoal.Shape.AARDVARK,(x,z)->x<16));
        assertNull(plan(new BlockPos(5,65,-1),Direction.EAST,DigBurrowGoal.Shape.AARDVARK,(x,z)->z<0));
    }

    @Test void nextPlanCanCrossAfterTheChunkArrives() {
        var mouth=new BlockPos(-1,65,8);
        var shape=DigBurrowGoal.Shape.PANGOLIN;
        assertNull(plan(mouth,Direction.EAST,shape,(x,z)->x<0));
        var found=plan(mouth,Direction.EAST,shape,(x,z)->true);
        assertNotNull(found);
        assertEquals(mouth.east(2),found.chamber());
        assertEquals(shape.cells(mouth,Direction.EAST),found.cells());
    }
}
