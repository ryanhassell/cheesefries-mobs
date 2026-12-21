package org.realisticworldgen.fabric;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Beluga;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.OrcaBreakoff.*;

class OrcaBreakoffTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final Vec3 feet=new Vec3(12.5,10.3,4.5);
    private final BlockPos edge=new BlockPos(12,12,15);
    private final Arc arc=new Arc();
    private int shallows=2,missing=90,reads;
    private BlockPos obstruction;
    private Block material=Blocks.STONE;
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
                    if(p.equals(obstruction)) yield material.defaultBlockState();
                    if(p.getY()>13) yield Blocks.AIR.defaultBlockState();
                    if(p.getZ()>=15&&p.getY()<=13-shallows) yield Blocks.SAND.defaultBlockState();
                    yield Blocks.WATER.defaultBlockState();
                }
                default->throw new AssertionError(m);
            });

    private Turn start() {
        arc.offer(sea,edge,feet,0);
        return arc.next(sea,feet,0,Vec3.ZERO,0,1,true);
    }

    @Test void actualDepthOwnsTheLastBiteEvenBeforeTheNextPodReading() {
        shallows=4;
        assertTrue(Beluga.harriable(depth(sea,edge)));
        assertNull(start());
        shallows=2;
        assertFalse(Beluga.harriable(depth(sea,edge)));
        assertNotNull(start());
        shallows=1;
        assertEquals(1,depth(sea,edge.above()));
        assertEquals(0,depth(sea,edge));
    }

    @Test void bothBanksCurveAwayWithTheExistingSwimPushAndDrag() {
        for(int id=0;id<2;id++) {
            arc.offer(sea,edge,feet,0);
            var here=feet;
            var velocity=new Vec3(0,0,.28);
            float yaw=0;
            for(int t=0;t<LENGTH;t++) {
                var turn=arc.next(sea,here,yaw,velocity,t,id,true);
                assertNotNull(turn,"tick "+t);
                var forward=turn.aim().subtract(here).normalize();
                float next=(float)Math.toDegrees(Math.atan2(forward.z,forward.x))-90;
                assertTrue(Math.abs(Mth.wrapDegrees(next-yaw))<=6.001);
                yaw=next;
                if(turn.brake()) velocity=velocity.multiply(.76,1,.76);
                velocity=velocity.add(forward.scale(Orca.SWIM_SPEED*.021*PACE));
                here=here.add(velocity);
                velocity=velocity.scale(.9);
                assertTrue(here.z<9);
                assertEquals(feet.y,here.y,1e-6);
            }
            assertTrue((here.x-feet.x)*(id==0?1:-1)>3.5);
            assertTrue(velocity.z<-.04);
            assertNull(arc.next(sea,here,yaw,velocity,LENGTH,id,true));
        }
    }

    @Test void noTurnForCalvesMothersInjuryLowAirOrOversize() {
        assertTrue(eligible(false,false,0,300,300,1));
        assertFalse(eligible(true,false,0,300,300,1));
        assertFalse(eligible(false,true,0,300,300,1));
        assertFalse(eligible(false,false,1,300,300,1));
        assertFalse(eligible(false,false,0,299,300,1));
        assertFalse(eligible(false,false,0,300,300,1.2F));
    }

    @Test void noRemoteOrPointBlankTurnsAndNoIdleSearch() {
        for(int i=0;i<2000;i++) assertFalse(arc.pending(i));
        for(var bad:new BlockPos[]{edge.north(6),edge.south(8),edge.above(6)}) {
            arc.offer(sea,bad,feet,0);
            assertFalse(arc.pending(0));
        }
        assertEquals(0,reads);
    }

    @Test void missedWindowAndInterruptedMovementDoNotResume() {
        arc.offer(sea,edge,feet,10);
        assertTrue(arc.pending(14));
        assertFalse(arc.pending(15));
        assertNull(arc.next(sea,feet,0,Vec3.ZERO,15,0,true));
        assertNotNull(start());
        assertNull(arc.next(sea,feet,0,Vec3.ZERO,1,1,false));
        assertNull(arc.next(sea,feet,0,Vec3.ZERO,2,1,true));
        assertNotNull(start());
        assertNull(arc.next(sea,feet,0,Vec3.ZERO,2,1,true));
    }

    @Test void rejectsIceOverTheDorsalAndRockByTheFlukes() {
        material=Blocks.ICE;
        obstruction=new BlockPos(12,14,4);
        assertNull(start());
        material=Blocks.STONE;
        obstruction=new BlockPos(12,10,0);
        assertNull(start());
        obstruction=null;
        assertNotNull(start());
    }

    @Test void aNewObstacleOrSuddenPushReleasesMovement() {
        assertNotNull(start());
        obstruction=new BlockPos(12,11,6);
        assertNull(arc.next(sea,feet,0,Vec3.ZERO,1,1,true));
        obstruction=null;
        assertNotNull(start());
        assertNull(arc.next(sea,feet,0,new Vec3(0,.15,0),1,1,true));
    }

    @Test void cannotReadAMissingRefugeOrMargin() {
        missing=0;
        assertNull(start());
        assertEquals(0,reads);
        missing=1;
        var nearBorder=feet.add(1,0,0);
        arc.offer(sea,edge.east(),nearBorder,0);
        assertNull(arc.next(sea,nearBorder,0,Vec3.ZERO,0,1,true));
        // At the original position the first turn fits, then the tail swings over x=16.
        assertNotNull(start());
        assertNull(arc.next(sea,feet,6,Vec3.ZERO,1,1,true));
        missing=90;
        assertNotNull(start());
        missing=0;
        assertNull(arc.next(sea,feet,0,Vec3.ZERO,1,1,true));
    }

    @Test void openingTheChannelEndsThePassAtTheNextDepthCheck() {
        assertNotNull(start());
        shallows=4;
        for(int i=1;i<4;i++) assertNotNull(arc.next(sea,feet,0,Vec3.ZERO,i,1,true));
        assertNull(arc.next(sea,feet,0,Vec3.ZERO,4,1,true));
    }

    @Test void alreadyDepartingAdultsKeepTheirCourse() {
        arc.offer(sea,edge,feet,10);
        assertNull(arc.next(sea,feet,180,Vec3.ZERO,10,1,true));
    }
}
