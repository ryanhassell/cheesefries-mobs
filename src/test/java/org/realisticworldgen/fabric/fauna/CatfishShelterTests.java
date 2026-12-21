package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CatfishShelterTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final BlockPos hole=new BlockPos(8,20,12),end=hole.south(3);
    private final Vec3 feet=Vec3.atBottomCenterOf(hole);
    private final Map<BlockPos,BlockState> blocks=new HashMap<>();
    private final CatfishShelter shelter=new CatfishShelter();
    private int missing=-1,reads;
    private final LevelReader pool=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[1]!=missing;
                case "getMinY"->-64;
                case "getMaxY"->319;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getZ()>>4);
                    reads++;
                    yield blocks.getOrDefault(p,(p.getY()<20?Blocks.CLAY:Blocks.WATER).defaultBlockState());
                }
                default->throw new AssertionError(m);
            });

    private BlockPos start(long tick) {return shelter.step(pool,hole,feet,1,tick,true,true);}
    private void roof() {blocks.put(end.above(2),Blocks.DIRT.defaultBlockState());}

    @Test void leavesOpenWaterOnlyAfterSettlingAndWaitsBetweenLooks() {
        assertNull(shelter.step(pool,hole,feet,1,0,false,true));
        assertNull(shelter.step(pool,hole,feet.add(.4,0,0),1,0,true,true));
        assertEquals(0,reads);
        assertNull(start(0));
        assertEquals(13,reads);
        roof();
        for(int t=1;t<CatfishRules.SCAN_EVERY;t++) assertNull(start(t));
        assertEquals(13,reads);
        assertEquals(end,start(CatfishRules.SCAN_EVERY));
    }

    @Test void swimTurnsBeforeMovingAndReturnsToSlowBarbels() {
        for(var dir:Direction.Plane.HORIZONTAL) for(float size:new float[]{.8F,1F,1.2F}) {
            blocks.clear();
            var to=hole.relative(dir,3);
            blocks.put(to.above(2),Blocks.MUDDY_MANGROVE_ROOTS.defaultBlockState());
            var lane=new CatfishShelter();
            Vec3 at=feet.add(.2,-.125,-.15);
            float yaw=dir.toYRot()+180;
            int settle=Catfish.SETTLE_TICKS;
            boolean lifted=false;
            for(int t=0;t<150;t++) {
                assertEquals(to,lane.step(pool,hole,at,size,t,settle==Catfish.SETTLE_TICKS,true));
                float next=CatfishShelter.turn(at,to,yaw);
                assertTrue(Math.abs(Mth.wrapDegrees(next-yaw))<=10.01);
                yaw=next;
                var v=CatfishShelter.glide(at,to,yaw,size);
                if(t==0) assertEquals(0,v.horizontalDistance(),1e-8);
                assertTrue(v.horizontalDistance()<=Catfish.CRUISE_SPEED+1e-7);
                assertTrue(v.y<=Catfish.CLIMB&&v.y>=-Catfish.SINK);
                settle=Catfish.settleStep(settle,v.equals(Vec3.ZERO));
                lifted|=settle==0;
                at=at.add(v);
            }
            assertTrue(lifted);
            assertTrue(CatfishShelter.distance(at,to)<=.12);
            assertEquals(Catfish.SETTLE_TICKS,settle);
            assertEquals(.05F,Catfish.barbelRate(settle/(float)Catfish.SETTLE_TICKS,false),.001F);
        }
    }

    @Test void rejectsFlowObstaclesBreaksInTheBedAndShallowPools() {
        roof();
        var middle=hole.south();
        for(var p:new BlockPos[]{middle,middle.west(),middle.above(),end.east(),hole.above(2),middle.below()}) {
            blocks.put(p,Blocks.AIR.defaultBlockState());
            assertNull(new CatfishShelter().step(pool,hole,feet,1,0,true,true));
            blocks.remove(p);
        }
        blocks.put(middle,Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,2));
        assertNull(start(0));
        blocks.put(middle,Blocks.OAK_SLAB.defaultBlockState());
        assertNull(start(400));
        blocks.put(middle,Blocks.LAVA.defaultBlockState());
        assertNull(start(800));
        blocks.remove(middle);
        assertEquals(end,start(1200));
    }

    @Test void protectsGiantAndRejectsDistantOrArtificialCover() {
        roof();
        assertNull(shelter.step(pool,hole,feet,CatfishRules.GIANT_MIN,0,true,true));
        assertEquals(0,reads);
        blocks.put(end.above(2),Blocks.GLASS.defaultBlockState());
        blocks.put(end.south().above(2),Blocks.STONE.defaultBlockState());
        assertNull(start(0));
    }

    @Test void stopsBeforeReadingAnUnloadedTurnMargin() {
        roof();
        missing=1;
        assertNull(start(0));
        missing=-1;
        assertEquals(end,start(400));
        missing=1;
        assertNull(start(401));
        assertFalse(shelter.active());
    }

    @Test void disturbanceAndExplicitInterruptDoNotRestartTheSwim() {
        roof();
        assertEquals(end,start(0));
        reads=0;
        assertNull(shelter.step(pool,hole,feet,1,1,false,false));
        assertFalse(shelter.active());
        assertNull(start(2));
        assertEquals(0,reads);
        assertEquals(end,start(400));
        shelter.stop();
        assertNull(start(401));
        assertFalse(shelter.active());
    }

    @Test void anObstructionOrPushCancelsAnActiveLane() {
        roof();
        assertEquals(end,start(0));
        blocks.put(hole.south(2),Blocks.STONE.defaultBlockState());
        assertNull(start(1));
        blocks.remove(hole.south(2));
        assertEquals(end,start(400));
        assertNull(shelter.step(pool,hole,feet.add(.5,0,1),1,401,false,true));
        assertEquals(end,start(800));
        assertNull(shelter.step(pool,hole,feet.add(0,.6,1),1,801,false,true));
    }

    @Test void fixedFishTimesOutAndDoesNotSpin() {
        roof();
        assertEquals(end,start(0));
        assertNull(start(100));
        assertFalse(shelter.active());
        assertNull(start(101));
    }

    @Test void depthGaugeUsesTheOpenHoleOnlyWhileAvailable() {
        var far=hole.south(2);
        var near=far.south(3);
        blocks.put(near.above(2),Blocks.CLAY.defaultBlockState());
        assertEquals(near,shelter.surfaceColumn(pool,null,near));
        assertEquals(near,shelter.step(pool,far,Vec3.atBottomCenterOf(far),1,1,true,true));
        assertEquals(far,shelter.surfaceColumn(pool,far,near));
        blocks.put(far,Blocks.STONE.defaultBlockState());
        assertEquals(near,shelter.surfaceColumn(pool,far,near));
        blocks.remove(far);
        missing=0;
        assertEquals(near,shelter.surfaceColumn(pool,far,near));
        assertFalse(CatfishRules.worthMoving(4,5));
        assertTrue(CatfishRules.worthMoving(4,6));
    }

    @Test void checksAreSparseAtRestAndCoverIsReleasedIfLost() {
        roof();
        assertEquals(end,start(0));
        var there=Vec3.atBottomCenterOf(end);
        assertEquals(end,shelter.step(pool,hole,there,1,60,false,true));
        reads=0;
        blocks.clear();
        for(int t=61;t<100;t++) assertEquals(end,shelter.step(pool,hole,there,1,t,false,true));
        assertEquals(0,reads);
        assertNull(shelter.step(pool,hole,there,1,100,true,true));
        assertFalse(shelter.active());
    }
}
