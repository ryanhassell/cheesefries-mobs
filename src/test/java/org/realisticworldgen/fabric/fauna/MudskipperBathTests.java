package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MudskipperBathTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final Vec3 feet=new Vec3(15.75,19.875,8.5);
    private final BlockPos pool=new BlockPos(15,20,8);
    private final Map<BlockPos,BlockState> changes=new HashMap<>();
    private final MudskipperBath bath=new MudskipperBath();
    private int missing=-1,reads;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt","hasChunksAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[0]!=missing;
                case "getMinY"->-64;
                case "getMaxY"->319;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4);
                    reads++;
                    yield changes.getOrDefault(p,(p.getY()>20?Blocks.AIR:p.getY()==20?Blocks.WATER:Blocks.MUD).defaultBlockState());
                }
                default->throw new AssertionError(m);
            });

    private byte tick(int t) {return bath.step(sea,t,feet,t==1,true,true);}
    private void begin() {
        for(int t=1;t<30;t++)assertEquals(0,tick(t));
        assertEquals(0,reads);
        assertEquals(MudskipperBath.START,tick(30));
    }

    @Test void dryReturnArmsOnceBeforeMoistureRecovers() {
        float moist=1;
        for(int i=0;i<410;i++)moist=Mudskipper.moistStep(moist,false,false);
        assertTrue(Mudskipper.wantsWet(moist,Mudskipper.rollWetBelow(0),false));
        for(int t=1;t<=90;t++) {
            boolean entry=MudskipperBath.arrivedDry(true,t>1,410+t,moist);
            assertEquals(t==1,entry);
            moist=Mudskipper.moistStep(moist,true,false);
            assertEquals(t==30?MudskipperBath.START:0,bath.step(sea,t,feet,entry,true,true));
            if(t==30)assertEquals(1F,moist);
        }
        assertFalse(bath.pending());
        assertFalse(MudskipperBath.arrivedDry(true,false,500,1));
        assertFalse(MudskipperBath.arrivedDry(true,false,1,.1F));
        assertFalse(MudskipperBath.arrivedDry(false,false,500,.1F));
    }

    @Test void recessedMudAndFullHeightRootsUseTheirOwnSupport() {
        assertTrue(MudskipperBath.pool(sea,feet));
        assertFalse(MudskipperBath.pool(sea,feet.add(0,.125,0)));
        changes.put(pool.below(),Blocks.MUDDY_MANGROVE_ROOTS.defaultBlockState());
        assertFalse(MudskipperBath.pool(sea,feet));
        assertTrue(MudskipperBath.pool(sea,feet.add(0,.125,0)));
        changes.put(pool.below(),Blocks.SAND.defaultBlockState());
        assertFalse(MudskipperBath.pool(sea,feet.add(0,.125,0)));
    }

    @Test void deepWaterCurrentsAndRaisedEdgesAreSkipped() {
        changes.put(pool.above(),Blocks.WATER.defaultBlockState());
        assertFalse(MudskipperBath.pool(sea,feet));
        changes.clear();
        changes.put(pool.east(),Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,2));
        assertFalse(MudskipperBath.pool(sea,feet));
        changes.clear();
        changes.put(pool.east().below(),Blocks.STONE.defaultBlockState());
        assertFalse(MudskipperBath.pool(sea,feet));
    }

    @Test void unloadInterruptsWithoutReadingPastTheBoundary() {
        begin();
        int before=reads;
        missing=1;
        assertEquals(MudskipperBath.STOP,tick(31));
        assertEquals(before,reads);
        missing=-1;
        for(int t=32;t<400;t++)assertEquals(0,tick(t));
        assertEquals(before,reads);
        assertFalse(bath.pending());
    }

    @Test void rockInTheSweptAreaStopsAnActiveDip() {
        begin();
        changes.put(pool.east(),Blocks.STONE.defaultBlockState());
        assertEquals(MudskipperBath.STOP,tick(31));
        assertEquals(0,tick(32));
    }

    @Test void alarmMovementAndTimeGapCancelAndRespectCooldown() {
        for(int i=0;i<3;i++) {
            var b=new MudskipperBath();
            for(int t=1;t<=30;t++)b.step(sea,t,feet,t==1,true,true);
            assertEquals(MudskipperBath.STOP,b.step(sea,i==2?32:31,feet,false,i!=0,i!=1));
            assertFalse(b.pending());
            assertEquals(0,b.step(sea,329,feet,true,true,true));
            assertFalse(b.pending());
            for(int t=330;t<359;t++)assertEquals(0,b.step(sea,t,feet,t==330,true,true));
            assertEquals(MudskipperBath.START,b.step(sea,359,feet,false,true,true));
        }
    }

    @Test void movementResetsSettlingAndAnUnloadedStartDoesNoReads() {
        missing=1;
        for(int t=1;t<=34;t++) {
            assertEquals(0,bath.step(sea,t,feet,t==1,true,t!=30));
            assertEquals(t<34,bath.pending());
        }
        assertEquals(0,reads);
    }

    @Test void neverBrakesASwimmingFishOrWaitsForever() {
        for(int t=1;t<=90;t++)assertEquals(0,bath.step(sea,t,feet,t==1,true,t>80));
        assertEquals(0,reads);
        assertFalse(bath.pending());
    }
}
