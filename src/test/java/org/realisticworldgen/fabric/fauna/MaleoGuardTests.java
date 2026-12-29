package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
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

    private static final class Apron {
        final BlockPos pit=new BlockPos(-16,70,15);
        final BlockPos hen=pit.above(),guard=hen.east();
        final java.util.Map<BlockPos,net.minecraft.world.level.block.Block> obstacles=new java.util.HashMap<>();
        final net.minecraft.world.level.border.WorldBorder border=new net.minecraft.world.level.border.WorldBorder();
        boolean northLoaded=true;
        int reads;
        final LevelReader level=(LevelReader)java.lang.reflect.Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
                new Class<?>[]{LevelReader.class},(proxy,method,args)->{
                    if(method.getName().equals("getWorldBorder"))return border;
                    var pos=(BlockPos)args[0];
                    boolean loaded=northLoaded||pos.getZ()>=pit.getZ();
                    if(method.getName().equals("hasChunkAt"))return loaded;
                    assertTrue(loaded);
                    assertEquals("getBlockState",method.getName());
                    assertTrue(pos.getY()==70||pos.getY()==71);
                    reads++;
                    return obstacles.getOrDefault(pos,pos.getY()==70?Blocks.GRAVEL:Blocks.AIR).defaultBlockState();
                });
    }

    @Test void leaveSideBySideWithoutDoublingBackAcrossTheScrape() {
        var a=new Apron();
        for(var heading:Direction.Plane.HORIZONTAL) {
            var side=a.hen.relative(heading.getClockWise());
            assertEquals(heading,Maleo.departure(a.level,a.pit,a.hen,side,heading));
        }
        assertEquals(48,a.reads);
        assertEquals(Direction.SOUTH,Maleo.departure(a.level,a.pit,a.hen.south(),a.guard.south(),Direction.NORTH));
        assertNull(Maleo.departure(a.level,a.pit,a.hen,a.hen,Direction.SOUTH));
        assertNull(Maleo.departure(a.level,a.pit,a.hen,a.guard.above(),Direction.SOUTH));
    }

    @Test void aSingleUnsafeLaneRedirectsBothOrLeavesThemToForage() {
        var a=new Apron();
        for(int i=1;i<=3;i++) {
            a.obstacles.clear();
            a.obstacles.put(a.guard.north(i).below(),Blocks.WATER);
            assertEquals(Direction.SOUTH,Maleo.departure(a.level,a.pit,a.hen,a.guard,Direction.NORTH));
            a.obstacles.put(a.hen.south(i),Blocks.STONE);
            assertNull(Maleo.departure(a.level,a.pit,a.hen,a.guard,Direction.NORTH));
        }
        a.obstacles.clear();
        a.northLoaded=false;
        a.reads=0;
        a.obstacles.put(a.hen.south().below(),Blocks.MAGMA_BLOCK);
        assertNull(Maleo.departure(a.level,a.pit,a.hen,a.guard,Direction.NORTH));
        assertEquals(2,a.reads);
        a.obstacles.put(a.hen.south().below(),Blocks.AIR);
        assertNull(Maleo.departure(a.level,a.pit,a.hen,a.guard,Direction.NORTH));
    }
}
