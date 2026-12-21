package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class KrillIceEdgeTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final KrillIceEdge graze=new KrillIceEdge();
    private final Vec3 feet=new Vec3(15.5,58.5,4.5);
    private final Vec3 drift=new Vec3(.013,0,.016);
    private final BlockPos roof=new BlockPos(15,62,4);
    private final HashMap<BlockPos,BlockState> changes=new HashMap<>();
    private int missing=99,reads;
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
                    if(changes.containsKey(p))yield changes.get(p);
                    if(p.getY()>62)yield Blocks.AIR.defaultBlockState();
                    yield (p.getY()==62&&p.getX()<=15?Blocks.ICE:Blocks.WATER).defaultBlockState();
                }
                default->throw new AssertionError(m);
            });

    private Vec3 next(int tick,Vec3 at,boolean free) {
        return graze.due(tick,0)?graze.step(sea,tick,at,61+8.0/9,drift,free):drift;
    }

    @Test void nightRiseDipAndReturnFollowTheOriginalSpeedAndBand() {
        int base=0;
        for(double depth:new double[]{1.5,3,4.11,4.19}) {
            Vec3 start=feet.add(0,3-depth,0),at=start;
            double highest=start.y,lowestAtLip=62;
            int first=-1,t=0;
            for(;t<=420;t++) {
                var v=next(base+t,at,true);
                if(v==drift)break;
                assertEquals(0,v.horizontalDistance());
                assertTrue(Math.abs(v.y)<=KrillSwarm.RISE);
                at=at.add(v);
                assertTrue(at.y>=start.y-.001&&at.y+KrillSwarm.HEIGHT<62);
                highest=Math.max(highest,at.y);
                if(first<0&&at.y>=60.69)first=t;
                if(first>=0&&t-first<55)lowestAtLip=Math.min(lowestAtLip,at.y);
            }
            assertEquals(60.7,highest,.002);
            assertEquals(60.46,lowestAtLip,.002);
            assertEquals(start.y,at.y,.021);
            assertTrue(t>first+60&&t<420);
            assertFalse(graze.due(base+1180,0));
            assertTrue(graze.due(base+1200,0));
            base+=1200;
        }
    }

    @Test void namePersistenceAndScatterEachCancelWithoutReadingBlocks() {
        for(int flag=0;flag<4;flag++) {
            int tick=1200*flag;
            assertTrue(next(tick,feet,true).y>0);
            int before=reads;
            boolean allowed=KrillIceEdge.mayGraze(flag!=0,flag==1?1:0,flag==2,flag==3);
            assertSame(drift,next(tick+1,feet,allowed));
            assertSame(drift,next(tick+20,feet,true));
            assertEquals(before,reads);
        }
        assertTrue(KrillIceEdge.mayGraze(true,0,false,false));
    }

    @Test void noLookingOnIdleTicksOrDuringCooldown() {
        for(int tick=1;tick<20;tick++)assertSame(drift,next(tick,feet,true));
        assertEquals(0,reads);
        assertTrue(graze.due(19,1));
        assertFalse(graze.due(19,2));
        assertTrue(next(20,feet,true).y>0);
        int before=reads;
        for(int tick=21;tick<1220;tick++)assertSame(drift,next(tick,feet,tick!=21));
        assertEquals(before,reads);
    }

    @Test void noOpenWaterNoGrazing() {
        for(var block:new BlockState[]{Blocks.ICE.defaultBlockState(),Blocks.AIR.defaultBlockState(),
                Blocks.WATER.defaultBlockState().setValue(BlockStateProperties.LEVEL,3)}) {
            changes.put(roof.east(),block);
            assertSame(drift,next(0,feet,true));
        }
        changes.clear();
        changes.put(roof.east().above(),Blocks.STONE.defaultBlockState());
        assertSame(drift,next(0,feet,true));
        changes.clear();
        changes.put(roof,Blocks.WATER.defaultBlockState());
        assertSame(drift,next(0,feet,true));
    }

    @Test void shallowAndDeepCloudsStayOnTheirOriginalCourse() {
        assertSame(drift,next(0,feet.add(0,-1.21,0),true));
        assertSame(drift,next(0,feet.add(0,1.51,0),true));
        assertSame(drift,next(0,feet,false));
        assertEquals(0,reads);
    }

    @Test void meltEndsThePauseImmediately() {
        assertTrue(next(0,feet,true).y>0);
        changes.put(roof,Blocks.WATER.defaultBlockState());
        assertSame(drift,next(1,feet,true));
    }

    @Test void neverFetchTheChunkAcrossTheLip() {
        missing=1;
        assertSame(drift,next(0,feet,true));
        missing=0;
        assertSame(drift,next(20,feet,true));
        missing=99;
        assertTrue(next(40,feet,true).y>0);
        missing=1;
        assertSame(drift,next(41,feet,true));
    }

    @Test void evenTheFarCornerOfTheCloudMustFit() {
        var corner=roof.west().north().below();
        changes.put(corner,Blocks.STONE.defaultBlockState());
        assertSame(drift,next(0,feet,true));
        changes.clear();
        assertTrue(next(1200,feet,true).y>0);
        changes.put(corner.below(3),Blocks.AIR.defaultBlockState());
        assertSame(drift,next(1201,feet.add(0,.02,0),true));
    }

    @Test void noDraggedCloudOrUnboundedHold() {
        assertTrue(next(0,feet,true).y>0);
        assertSame(drift,next(1,feet.add(1,0,0),true));
        assertTrue(next(1200,feet,true).y>0);
        assertSame(drift,next(1620,feet,true));
    }

    @Test void aRefrozenOpeningAbortsEvenWhenTheIceOverheadRemains() {
        assertTrue(next(0,feet,true).y>0);
        changes.put(roof.east(),Blocks.ICE.defaultBlockState());
        assertSame(drift,next(1,feet,true));
    }

    @Test void missingChunkOnTheOppositeSideOfOpenWaterAlsoStopsTheRise() {
        changes.put(roof.west(),Blocks.WATER.defaultBlockState());
        missing=1;
        assertSame(drift,next(0,feet,true));
    }
}
