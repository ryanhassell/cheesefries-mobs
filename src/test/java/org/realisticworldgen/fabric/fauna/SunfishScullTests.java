package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SunfishScullTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final UUID diver=new UUID(7,9);
    private final Vec3 feet=new Vec3(8.5,20.94,13.5),eye=feet.add(1,-.55,5);
    private final BlockPos site=BlockPos.containing(feet);
    private final Map<BlockPos,BlockState> blocks=new HashMap<>();
    private final SunfishScull scull=new SunfishScull();
    private int missing=-1,reads;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt","hasChunksAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[1]!=missing;
                case "getMinY"->-64;
                case "getMaxY"->319;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getZ()>>4);
                    reads++;
                    yield blocks.getOrDefault(p,(p.getY()>=22?Blocks.AIR:Blocks.WATER).defaultBlockState());
                }
                default->throw new AssertionError(m);
            });

    private byte tick(int t) {return scull.step(sea,t,feet,0,diver,eye);}
    private void begin() {
        for(int i=1;i<10;i++)assertEquals(0,tick(i));
        assertEquals(0,reads);
        assertEquals(SunfishScull.RIGHT,tick(10));
    }

    @Test void onlyAQuietDiverAheadBeyondTheAlarmRadius() {
        var aim=feet.add(0,.68,0).subtract(eye).normalize();
        assertTrue(SunfishScull.watching(feet,0,eye,aim));
        assertFalse(SunfishScull.watching(feet,180,eye,aim));
        assertFalse(SunfishScull.watching(feet,0,eye,aim.scale(-1)));
        for(var p:new Vec3[]{feet.add(0,0,4),feet.add(0,-.4,6.6),feet.add(0,.8,5),feet.add(0,-3,5)})
            assertFalse(SunfishScull.watching(feet,0,p,feet.subtract(p).normalize()));
    }

    @Test void neverDuringAscentUnrollingAlarmOrSwimming() {
        assertTrue(SunfishScull.basking(100,62,0,new Vec3(.001,0,0)));
        assertFalse(SunfishScull.basking(100,61,0,Vec3.ZERO));
        assertFalse(SunfishScull.basking(99,100,0,Vec3.ZERO));
        assertFalse(SunfishScull.basking(100,100,180,Vec3.ZERO));
        assertFalse(SunfishScull.basking(100,100,0,new Vec3(.025,0,0)));
        assertFalse(scull.due(12,0,125));
        assertFalse(scull.due(13,0,100));
        assertTrue(scull.due(24,0,100));
    }

    @Test void tenTicksOfQuietOneStrokeAndACooldown() {
        begin();
        for(int t=11;t<=36;t++)assertEquals(0,tick(t));
        assertNull(scull.viewer());
        int before=reads;
        for(int t=37;t<250;t++)assertEquals(0,tick(t));
        assertEquals(before,reads);
        for(int t=250;t<260;t++) {
            var otherSide=eye.add(-2,.008*Math.sin(t),0);
            assertEquals(t==259?SunfishScull.LEFT:0,scull.step(sea,t,feet,0,diver,otherSide));
        }
    }

    @Test void suddenAndCumulativeMotionOrObserverChangesStopTheStroke() {
        for(int test=0;test<5;test++) {
            var s=new SunfishScull();
            for(int i=1;i<=10;i++)assertEquals(i==10?SunfishScull.RIGHT:0,s.step(sea,i,feet,0,diver,eye));
            UUID who=test==1?null:test==2?new UUID(11,19):diver;
            if(test==4)for(int i=1;i<=6;i++)assertEquals(0,s.step(sea,10+i,feet,0,who,eye.add(0,0,i*.05)));
            assertEquals(SunfishScull.STOP,s.step(sea,test==4?17:11,test==3?feet.add(.17,0,0):feet,0,who,
                    test==0?eye.add(0,0,-.08):test==4?eye.add(0,0,.35):eye));
            assertNull(s.viewer());
            assertEquals(0,s.step(sea,18,feet,0,diver,eye));
        }
    }

    @Test void blockedCornersShallowsAndObscuredDiverGiveNoCue() {
        for(var block:new BlockPos[]{site.east().north(2),site.west().above(),site.above(2),
                BlockPos.containing(eye),site.south(3).east()}) {
            blocks.put(block,Blocks.STONE.defaultBlockState());
            var s=new SunfishScull();
            for(int i=1;i<=10;i++)assertEquals(0,s.step(sea,i,feet,0,diver,eye),block.toString());
            assertNull(s.viewer());
            blocks.clear();
        }
    }

    @Test void lostBoundaryAndMissedTicksCancel() {
        begin();
        missing=1;
        assertEquals(SunfishScull.STOP,tick(11));
        assertNull(scull.viewer());
        missing=-1;
        for(int t=250;t<=259;t++)assertEquals(t==259?SunfishScull.RIGHT:0,tick(t));
        assertEquals(SunfishScull.STOP,tick(261));
    }

    @Test void passiveDescentAllowsAFullStrokeButAnApproachDoesNot() {
        for(int t=1;t<=36;t++) {
            var here=eye.add(0,-.025*t,0);
            var aim=feet.add(0,.68,0).subtract(here).normalize();
            assertTrue(SunfishScull.watching(feet,0,here,aim));
            assertEquals(t==10?SunfishScull.RIGHT:0,scull.step(sea,t,feet,0,diver,here));
        }
        assertNull(scull.viewer());
        var closing=new SunfishScull();
        for(int t=1;t<9;t++)assertEquals(0,closing.step(sea,t,feet,0,diver,eye.add(0,0,-.05*t)));
        assertNull(closing.viewer());
    }

    @Test void structureAboveTheFinDuringTheStrokeInterruptsIt() {
        begin();
        blocks.put(site.east().north().above(2),Blocks.GLASS.defaultBlockState());
        assertEquals(SunfishScull.STOP,tick(11));
        assertNull(scull.viewer());
    }

    @Test void movingDiverCannotStartEvenWithClearWater() {
        for(int i=1;i<60;i++)assertEquals(0,scull.step(sea,i,feet,0,diver,eye.add(0,0,(i%2)*.10)));
        assertEquals(0,reads);
    }
}
