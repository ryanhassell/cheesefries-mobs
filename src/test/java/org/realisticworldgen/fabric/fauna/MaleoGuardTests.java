package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MaleoGuardTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void alarmIsForTheActiveDiggerWithinTheExistingWorkRadius() {
        for(var task:Maleo.Task.values()) {
            boolean digging=task==Maleo.Task.DIG||task==Maleo.Task.COVER;
            assertEquals(digging,Maleo.atWork(task,12));
            assertFalse(Maleo.atWork(task,Math.nextUp(12.0)));
        }
    }

    @Test void escapeLanesStaySeparateInAllDirections() {
        var guard=new BlockPos(-12,70,9);
        for(int sign:new int[]{1,-1}) {
            var east=guard.offset(14*sign,3,0);
            assertEquals(east.north(2),Maleo.alongside(guard,guard.north(2),east));
            assertEquals(east.south(2),Maleo.alongside(guard,guard.south(2),east));
            var south=guard.offset(0,3,14*sign);
            assertEquals(south.west(2),Maleo.alongside(guard,guard.west(2),south));
            assertEquals(south.east(2),Maleo.alongside(guard,guard.east(2),south));
        }
    }

    @Test void absentNearVerticalOrDistantDestinationsAreIgnored() {
        var guard=new BlockPos(0,70,0);
        assertNull(Maleo.alongside(guard,guard.east(),null));
        assertNull(Maleo.alongside(guard,guard.east(),guard.east(4)));
        assertNull(Maleo.alongside(guard,guard.east(),guard.above(20)));
        assertNull(Maleo.alongside(guard,guard.east(),guard.west(25)));
    }
}
