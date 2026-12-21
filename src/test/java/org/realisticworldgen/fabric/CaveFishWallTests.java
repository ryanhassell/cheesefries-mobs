package org.realisticworldgen.fabric;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CaveFishWallTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final Vec3 feet=new Vec3(8,20.1,14.6);
    private final BlockPos face=new BlockPos(9,20,14);
    private final CaveFishWall wall=new CaveFishWall();
    private final Map<BlockPos,BlockState> blocks=new HashMap<>();
    private int reads,missingX=90,missingZ=90;
    private final LevelReader pool=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[0]!=missingX&&(int)args[1]!=missingZ;
                case "getMinY"->-64;
                case "getMaxY"->319;
                case "getBlockState","getBrightness"->{
                    var p=(BlockPos)args[args.length-1];
                    assertNotEquals(missingX,p.getX()>>4);
                    assertNotEquals(missingZ,p.getZ()>>4);
                    reads++;
                    if(m.getName().equals("getBrightness")) yield 10;
                    yield blocks.getOrDefault(p,Blocks.WATER.defaultBlockState());
                }
                default->throw new AssertionError(m);
            });

    private void rock(BlockPos pos) {blocks.put(pos,Blocks.DEEPSLATE.defaultBlockState());}
    private void ledge() {rock(face);rock(face.south());}
    private CaveFishWall.Stroke step(int t) {return wall.step(pool,feet,1,0,t,1,true);}

    @Test void noSaltLayerMeansNoArtificialDive() {
        assertEquals(0,BlindCaveFish.layerPush(20,Double.NaN));
        assertEquals(0,BlindCaveFish.layerPush(18,20));
        assertEquals(-.004,BlindCaveFish.layerPush(19,20),1e-8);
        assertEquals(-BlindCaveFish.SINK,BlindCaveFish.layerPush(21,20));
    }

    @Test void aFlatWallTurnsDriftWithoutPushingIntoIt() {
        for(var normal:Direction.Plane.HORIZONTAL) for(int id:new int[]{1,2}) {
            var follow=new CaveFishWall();
            blocks.clear();
            int nx=normal.getStepX(),nz=normal.getStepZ();
            Vec3 here=new Vec3(8,20.1,8),origin=here;
            var facing=BlockPos.containing(here.x+nx*1.3,here.y,here.z+nz*1.3);
            rock(facing);
            rock(facing.relative(normal.getClockWise()));
            rock(facing.relative(normal.getCounterClockWise()));
            double x=nx,z=nz;
            int ticks=0;
            for(int i=0;i<61;i++) {
                var stroke=follow.step(pool,here,x,z,8-id+i,id,true);
                if(stroke==null) break;
                ticks++;
                assertTrue(x*stroke.x()+z*stroke.z()>=Math.cos(Math.toRadians(9))-.00001);
                assertTrue(stroke.speed()>=0&&stroke.speed()<=CaveFishWall.PACE);
                x=stroke.x();z=stroke.z();
                here=here.add(x*stroke.speed(),0,z*stroke.speed());
                assertEquals(0,(here.x-origin.x)*nx+(here.z-origin.z)*nz,1e-8);
            }
            assertTrue(ticks>40&&ticks<60);
            double along=(here.z-origin.z)*nx-(here.x-origin.x)*nz;
            assertTrue((id==1?along:-along)>=CaveFishWall.LENGTH);
            assertTrue(Math.abs(along)<=CaveFishWall.LENGTH+CaveFishWall.PACE);
        }
    }

    @Test void passStaysLevelWithVanillaDragButYieldsToVerticalForces() {
        ledge();
        Vec3 here=feet,v=new Vec3(.02,-.021,0);
        double x=1,z=0;
        for(int t=7;t<=67;t++) {
            var stroke=wall.step(pool,here,x,z,t,1,CaveFishWall.steady(v,BlindCaveFish.layerPush(here.y,Double.NaN)));
            if(stroke==null) break;
            x=stroke.x();z=stroke.z();
            // AbstractFish.travelInWater in 26.4.1, with no goal target or movement input.
            here=here.add(stroke.velocity());
            v=stroke.velocity().scale(.9).add(0,-.005,0);
        }
        assertEquals(feet.y,here.y,1e-8);
        assertTrue(here.z-feet.z>=CaveFishWall.LENGTH);
        assertFalse(CaveFishWall.steady(v,BlindCaveFish.layerPush(20,20)));
        assertFalse(CaveFishWall.steady(new Vec3(0,-.04,0),0));
        assertFalse(CaveFishWall.steady(new Vec3(.1,0,0),0));
    }

    @Test void noSurveyInOpenWaterAndNoTurnsAtGlassOrSingleStones() {
        for(int i=0;i<80;i++) assertNull(step(i));
        assertEquals(10,reads);
        rock(face);
        assertNull(step(87));
        blocks.put(face.south(),Blocks.GLASS.defaultBlockState());
        assertNull(step(95));
        ledge();
        assertNotNull(step(103));
    }

    @Test void narrowLanesAndMovingFluidDoNotQualify() {
        ledge();
        var middle=face.west().south();
        for(var obstacle:new BlockState[]{Blocks.AIR.defaultBlockState(),Blocks.STONE.defaultBlockState(),
                Blocks.OAK_SLAB.defaultBlockState(),Blocks.BUBBLE_COLUMN.defaultBlockState(),
                Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,1)}) {
            blocks.put(middle,obstacle);
            assertNull(step(7));
        }
        blocks.remove(middle);
        assertNull(wall.step(pool,feet.add(.3,0,0),1,0,7,1,true));
        assertNull(wall.step(pool,feet.add(-.4,0,0),1,0,7,1,true));
        assertNotNull(step(7));
    }

    @Test void closedSideCanYieldToTheOther() {
        ledge();
        rock(face.north());
        rock(face.west().south(2));
        var first=step(7);
        assertNotNull(first);
        assertTrue(first.z()<0);
    }

    @Test void aPushOrAChangedBlockImmediatelyReleasesSteering() {
        ledge();
        assertNotNull(step(7));
        rock(face.west());
        assertNull(step(8));
        blocks.remove(face.west());
        var other=new CaveFishWall();
        assertNotNull(other.step(pool,feet,1,0,7,1,true));
        assertNull(other.step(pool,feet.add(.2,0,0),1,0,8,1,true));
    }

    @Test void dangerAndExplicitStopLeaveARestBeforeAnotherTurn() {
        ledge();
        assertNotNull(step(7));
        reads=0;
        assertNull(wall.step(pool,feet,1,0,8,1,false));
        for(int t=9;t<=8+CaveFishWall.REST;t++) assertNull(step(t));
        assertEquals(0,reads);
        assertNotNull(step(175));
        wall.stop();
        assertNull(step(183));
    }

    @Test void aLaneNeverOpensTheNextChunk() {
        ledge();
        missingZ=1;
        assertNull(step(7));
        missingZ=90;
        assertNotNull(step(15));
        missingZ=1;
        assertNull(wall.step(pool,feet.add(0,0,.7),0,1,16,1,true));
    }

    @Test void lightSamplesAndCurrentChecksRespectBothSignsOfChunkBoundaries() {
        var edge=new BlockPos(15,20,0);
        missingX=1;
        assertFalse(CaveFishWall.flowReady(pool,edge));
        assertEquals(0,CaveFishWall.light(pool,edge.east(3)));
        missingX=90;
        missingZ=-1;
        assertFalse(CaveFishWall.flowReady(pool,edge));
        assertEquals(0,CaveFishWall.light(pool,edge.north(3)));
        assertEquals(0,reads);
        missingZ=90;
        assertTrue(CaveFishWall.flowReady(pool,edge));
        assertEquals(10,CaveFishWall.light(pool,edge.north(3)));
    }

    @Test void stalledFishCannotStayInTheTurn() {
        ledge();
        assertNotNull(step(7));
        for(int i=8;i<67;i++) assertNotNull(step(i));
        assertNull(step(67));
        assertNull(step(71));
    }
}
