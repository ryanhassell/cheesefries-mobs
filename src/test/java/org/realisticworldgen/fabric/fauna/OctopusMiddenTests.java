package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static net.minecraft.core.Direction.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.OctopusMidden.*;

class OctopusMiddenTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final Map<BlockPos,BlockState> blocks=new HashMap<>();
    private boolean loaded=true;
    private int reads;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt"->loaded||((BlockPos)args[0]).getX()<16;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertTrue(loaded||p.getX()<16);
                    reads++;
                    yield blocks.getOrDefault(p,Blocks.WATER.defaultBlockState());
                }
                default->throw new AssertionError(m);
            });

    @Test void onlyNearShellsCountAtEveryOrientation() {
        // Relative to a north-facing door, the west half is on the animal's left.
        int[][] masks={{0,1,3,3},{0,0,1,3},{2,2,2,3},{1,3,3,3}};
        for(Direction door:Direction.Plane.HORIZONTAL) {
            var facing=door;
            for(var expected:masks) {
                for(int n=1;n<=4;n++)assertEquals(expected[n-1],arms(door,facing,n),door+" "+facing+" "+n);
                facing=facing.getClockWise();
            }
        }
    }

    @Test void aSettledOctopusNeedsAnIntactFloodedDoorway() {
        var p=new BlockPos(15,11,4);
        var site=new OctopusDens.Site(p,EAST);
        var feet=new Vec3(15.4,11.02,4.5);
        assertTrue(settled(site,feet,new Vec3(-.006,0,0)));
        assertFalse(settled(site,feet.add(0,.15,0),Vec3.ZERO));
        assertFalse(settled(site,feet,new Vec3(0,0,.03)));
        blocks.put(p.above(),Blocks.STONE.defaultBlockState());
        blocks.put(p.east().below(),Blocks.SAND.defaultBlockState());
        assertNotNull(doorstep(sea,site));
        assertEquals(0,reachable(sea,site));
        blocks.put(p.east(),Blocks.SEA_PICKLE.defaultBlockState());
        assertEquals(0,reachable(sea,site));
        blocks.put(p.east(),Blocks.AIR.defaultBlockState());
        assertNull(doorstep(sea,site));
        blocks.remove(p.east());
        blocks.remove(p.above());
        assertNull(doorstep(sea,site));
        blocks.put(p.above(),Blocks.STONE.defaultBlockState());
        blocks.remove(p.east().below());
        assertNull(doorstep(sea,site));
        loaded=false;
        reads=0;
        assertEquals(0,reachable(sea,site));
        assertEquals(0,reads);
    }

    @Test void changingTheBedOrLosingTheDenCancelsWithoutSwitchingArms() {
        for(int replacement:new int[]{0,2}) {
            var brush=new OctopusMidden();
            assertFalse(brush.due(30,1));
            assertEquals(LEFT,brush.step(31,1,1));
            assertTrue(brush.active());
            assertEquals(0,brush.step(32,1,3));
            assertEquals(STOP,brush.step(33,1,replacement));
            assertFalse(brush.active());
            for(int t=34;t<31+DURATION+REST;t++)assertFalse(brush.due(t,1));
            assertEquals(RIGHT,brush.step(351,1,2));
        }
    }

    @Test void oneCuePerStrokeAndAlternatingArmsOnAFullBed() {
        var brush=new OctopusMidden();
        int starts=0;
        for(int t=0;t<640;t++) {
            byte cue=brush.step(t,0,3);
            if(cue!=0)assertEquals(starts++==0?LEFT:RIGHT,cue);
            assertEquals(t%320<DURATION,brush.active());
        }
        assertEquals(2,starts);
    }
}
