package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.*;

class BrineShrimpFilterTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final class Pool {
        boolean loaded=true,sky=true;
        int reads;
        BlockState corner=Blocks.WATER.defaultBlockState(),roof=Blocks.AIR.defaultBlockState();
        final LevelReader level=(LevelReader)Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{LevelReader.class},(proxy,method,args)->switch(method.getName()) {
                    case "hasChunksAt" -> {
                        assertArrayEquals(new Object[]{15,64,-1,16,64,0},args);
                        yield loaded;
                    }
                    case "getBlockState" -> {
                        assertTrue(loaded);
                        reads++;
                        var p=(BlockPos)args[0];
                        if(p.getY()==65) yield roof;
                        assertEquals(64,p.getY());
                        yield p.getX()==16&&p.getZ()==0?corner:Blocks.WATER.defaultBlockState();
                    }
                    case "canSeeSky" -> sky;
                    default -> throw new AssertionError(method);
                });
        boolean accepts(double depth,boolean day) {
            return BrineShrimpFilter.pool(level,new AABB(15.5,64.2,-.5,16.3,64.5,.3),64,depth,day);
        }
    }

    @Test void onlySunlitUnobstructedSourceWaterAcrossTheWholeSurface() {
        var p=new Pool();
        assertTrue(p.accepts(8./9,true));
        assertEquals(8,p.reads);
        assertTrue(p.accepts(1+8./9,true));
        p.sky=false;
        assertFalse(p.accepts(.89,true));
        p.sky=true;
        p.roof=Blocks.ICE.defaultBlockState();
        assertFalse(p.accepts(.89,true));
        p.roof=Blocks.AIR.defaultBlockState();
        for(var state:new BlockState[]{Blocks.AIR.defaultBlockState(),Blocks.STONE.defaultBlockState(),
                Blocks.BUBBLE_COLUMN.defaultBlockState(),Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,2)}) {
            p.corner=state;
            assertFalse(p.accepts(.89,true));
        }
    }

    @Test void noBlockReadsOnMissingChunkNightOrWrongDepth() {
        var p=new Pool();
        for(double d:new double[]{Double.NaN,.65,2.89}) assertFalse(p.accepts(d,true));
        assertFalse(p.accepts(.89,false));
        p.loaded=false;
        assertFalse(p.accepts(.89,true));
        assertEquals(0,p.reads);
    }

    private static BrineShrimpFilter ready() {
        var f=new BrineShrimpFilter();
        for(int i=0;i<60;i++) assertFalse(f.step(true,true,true,.6,0));
        assertFalse(f.step(true,false,true,.6,0));
        assertFalse(f.step(true,true,false,.6,0));
        assertFalse(f.step(false,true,true,.6,0));
        return f;
    }

    @Test void slowRiseAndReturnWithoutCrossingSurfaceOrBedAndNoImmediateRepeat() {
        for(double initial:new double[]{BrineShrimpSwarm.MIN_CENTRE_DEPTH,.42,.7}) {
            var f=ready();
            double depth=initial;
            for(int t=0;t<64;t++) {
                assertTrue(f.step(true,t%20==0,true,depth,-1));
                var v=BrineShrimpSwarm.velocity(0,-depth,0,0,0,0,-f.depth());
                assertEquals(0,v.horizontalDistance());
                assertTrue(Math.abs(v.y)<=.02);
                depth-=v.y;
                assertTrue(depth>.15&&depth+.15<8./9);
                if(t>=18&&t<44) assertEquals(.34,depth,1e-8);
            }
            assertEquals(initial,depth,1e-8);
            assertFalse(f.step(true,false,true,depth,-1));
            for(int t=0;t<339;t++) {
                assertFalse(f.needsLook());
                assertFalse(f.step(true,true,true,depth,-1));
            }
            assertTrue(f.step(true,true,true,depth,-1));
        }
    }

    @Test void threatNeedsNoHabitatCheckAndLossOfPoolStopsAtRecheck() {
        for(boolean safe:new boolean[]{true,false}) {
            var f=ready();
            assertTrue(f.step(true,true,true,.55,0));
            assertTrue(f.step(true,false,false,.54,0));
            assertFalse(f.step(safe,safe,false,.53,0));
            assertFalse(f.active());
            for(int i=0;i<240;i++) assertFalse(f.step(true,true,true,.55,0));
            assertTrue(f.step(true,true,true,.55,0));
        }
    }
}
