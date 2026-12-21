package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GardenEelWakeTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final GardenEelWake wake=new GardenEelWake();
    private final BlockPos hole=new BlockPos(15,50,15);
    private final Vec3 boat=new Vec3(15.5,55.8,13.5);
    private final Vec3 south=new Vec3(0,0,.25);
    private final Map<BlockPos,BlockState> changes=new HashMap<>();
    private int depth=6,reads,missingX=Integer.MIN_VALUE,missingZ=Integer.MIN_VALUE;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[0]!=missingX||(int)args[1]!=missingZ;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertFalse((p.getX()>>4)==missingX&&(p.getZ()>>4)==missingZ,"unloaded read");
                    reads++;
                    yield changes.getOrDefault(p,(p.getY()<50?Blocks.SAND:
                            p.getY()<50+depth?Blocks.WATER:Blocks.AIR).defaultBlockState());
                }
                default->throw new AssertionError(m);
            });

    @Test void theRetreatTravelsWithTheBoatAndOnlyAlongItsTrack() {
        var second=new GardenEelWake();
        var aside=new GardenEelWake();
        int a=40,b=40;
        for(int t=0;t<24;t++) {
            if(t%4==0) {
                var hull=boat.add(south.scale(t));
                wake.pass(sea,hole,hull,south,t);
                second.pass(sea,hole.south(3),hull,south,t);
                aside.pass(sea,hole.east(2),hull,south,t);
            }
            a=GardenEel.step(a,wake.retreat(t,Long.MAX_VALUE));
            b=GardenEel.step(b,second.retreat(t,Long.MAX_VALUE));
            assertFalse(aside.retreat(t,Long.MAX_VALUE));
            if(t==9) {assertEquals(0,a);assertEquals(40,b);}
        }
        assertEquals(0,b);
        assertFalse(wake.retreat(32,Long.MAX_VALUE));
        assertTrue(second.retreat(32,Long.MAX_VALUE));
    }

    @Test void shallowEdgeAndNaturalSandSpawnDepths() {
        for(depth=1;depth<=10;depth++) {
            wake.reset();
            wake.pass(sea,hole,boat.add(0,depth-6,0),south,0);
            assertEquals(depth>=2&&depth<=8,wake.retreat(0,Long.MAX_VALUE),"depth "+depth);
        }
    }

    @Test void vanillaBoatWaterlineAndAllFourSamplingPhases() {
        double level=55+Blocks.WATER.defaultBlockState().getFluidState().getOwnHeight();
        double landing=level-net.minecraft.world.entity.EntityTypes.OAK_BOAT.getHeight()+.101;
        var speed=new Vec3(0,0,.4);
        for(double y:new double[]{landing,level-.18,level-.01}) {
            for(int offset=0;offset<4;offset++) {
                wake.reset();
                for(int t=offset;t<20;t+=4)
                    wake.pass(sea,hole,new Vec3(15.5,y,11+.4*t),speed,t);
                assertTrue(wake.retreat(20,Long.MAX_VALUE));
            }
        }
    }

    @Test void stationaryRecedingCrossTrackAndDistantHullsCostNoBlockReads() {
        for(var velocity:new Vec3[]{Vec3.ZERO,new Vec3(0,0,.07),south.reverse(),new Vec3(.2,0,0)})
            wake.pass(sea,hole,boat,velocity,0);
        wake.pass(sea,hole,boat.add(0,0,-.51),south,0);
        wake.pass(sea,hole,boat.add(1.11,0,0),south,0);
        assertFalse(wake.retreat(0,Long.MAX_VALUE));
        assertEquals(0,reads);
    }

    @Test void brokenViewIceAndSubmergedOrAirborneHullDoNotAlarm() {
        var p=hole.above(3).north();
        for(var state:new BlockState[]{Blocks.STONE.defaultBlockState(),Blocks.AIR.defaultBlockState(),
                Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true),
                Blocks.BUBBLE_COLUMN.defaultBlockState()}) {
            changes.put(p,state);
            wake.pass(sea,hole,boat,south,0);
            assertFalse(wake.retreat(0,Long.MAX_VALUE));
        }
        changes.clear();
        changes.put(BlockPos.containing(boat).above(),Blocks.ICE.defaultBlockState());
        wake.pass(sea,hole,boat,south,0);
        changes.clear();
        wake.pass(sea,hole,boat.add(0,-1,0),south,0);
        wake.pass(sea,hole,boat.add(0,.15,0),south,0);
        assertFalse(wake.retreat(0,Long.MAX_VALUE));
    }

    @Test void missingHullAndIntermediateChunksFailClosed() {
        var corner=new Vec3(16.9,55.8,16.1);
        var way=new Vec3(-.28,0,-.12);
        missingX=1;missingZ=1;
        wake.pass(sea,hole,corner,way,0);
        assertEquals(0,reads);
        missingX=1;missingZ=0;
        wake.pass(sea,hole,corner,way,0);
        assertFalse(wake.retreat(0,Long.MAX_VALUE));
        missingX=-1;
        wake.pass(sea,hole,corner,way,0);
        assertTrue(wake.retreat(0,Long.MAX_VALUE));
    }

    @Test void wakeCannotRefreshDuringRetreatOrEmergenceAndLostSandClearsIt() {
        wake.pass(sea,hole,boat,south,0);
        int initial=reads;
        int height=40;
        for(int t=0;t<72;t++) {
            if(t%4==0)wake.pass(sea,hole,boat,south,t);
            height=GardenEel.step(height,wake.retreat(t,Long.MAX_VALUE));
            if(t==31)assertEquals(0,height);
            if(t==45)assertEquals(14,height);
        }
        assertEquals(40,height);
        assertEquals(initial,reads);
        wake.pass(sea,hole,boat,south,72);
        assertTrue(wake.retreat(72,Long.MAX_VALUE));
        wake.reset();
        assertFalse(wake.retreat(73,Long.MAX_VALUE));
    }

    @Test void diverStillOverridesTheWakeDuringItsCooldown() {
        wake.pass(sea,hole,boat,south,0);
        int h=0;
        long start=32+GardenEel.delay(2);
        for(int t=32;t<45;t++) {
            h=GardenEel.step(h,wake.retreat(t,start));
            if(t==41)assertEquals(10,h);
        }
        assertEquals(0,h);
    }
}
