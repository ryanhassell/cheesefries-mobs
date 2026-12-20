package org.realisticworldgen.fabric;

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
import static org.realisticworldgen.fabric.FlyingFish.*;
import static org.realisticworldgen.fabric.FlyingFishFlight.*;

class FlyingFishFlightTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final Map<BlockPos,BlockState> blocks=new HashMap<>();
    private int missing=Integer.MAX_VALUE,reads,hulls;
    private boolean boat;
    private final double top=10+8D/9;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunk"->(int)args[0]!=missing;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4,"read across an unloaded border");
                    reads++;
                    yield blocks.getOrDefault(p,(p.getY()<=10?Blocks.WATER:Blocks.AIR).defaultBlockState());
                }
                default->throw new AssertionError(m);
            });

    private FlyingFishFlight flight(double reach,Vec3 forward) {
        return new FlyingFishFlight(forward.x,forward.z,reach,true,p->{hulls++;return !boat;});
    }

    @Test void wetRunUpThenOneToThreeSkipsAndReentryAcrossTheReachBand() {
        for(int yaw=0;yaw<360;yaw+=45) for(double depth:new double[]{.2,1.5,4.5,5.99})
            for(double reach:new double[]{10,12,14,15,17,18}) {
                var heading=Vec3.directionFromRotation(0,yaw).normalize();
                var run=flight(reach,heading);
                var at=new Vec3(-.2,top-depth,2.2);
                var velocity=Vec3.ZERO;
                double peak=0;
                int beats=0,elapsed=0,last=-100;
                hulls=0;
                for(;elapsed<110;elapsed++) {
                    int before=reads;
                    boolean wet=at.y<top;
                    var step=run.next(sea,at,velocity,wet,1);
                    if(step==null) break;
                    assertTrue(reads-before<=20);
                    if(wet) {
                        assertFalse(run.airborne());
                        assertEquals(0,run.flown());
                        assertTrue(step.motion().y>0&&step.motion().y<=UP);
                    } else assertTrue(run.airborne());
                    at=at.add(step.motion());
                    peak=Math.max(peak,at.y-top);
                    velocity=step.velocity();
                    if(step.splash()!=null) {
                        assertTrue(elapsed-last>SCULL_SHOW);
                        last=elapsed;
                        beats++;
                        assertEquals(beats,hulls);
                        assertEquals(top,step.splash().y,.00001);
                        assertEquals(SCULL_GAP,at.y-top,.00001);
                        assertEquals(SCULL_AFT,at.subtract(step.splash()).dot(heading),.00001);
                        assertTrue(step.motion().y<=0);
                        assertEquals(SCULL_LIFT,velocity.y);
                    }
                }
                assertTrue(elapsed<110&&run.airborne()&&at.y<top,"back in the water yaw "+yaw+" elapsed "+elapsed+" depth "+depth+" at "+at+" airborne "+run.airborne());
                assertTrue(peak>1&&peak<1.5);
                assertTrue(run.flown()>=REACH_MIN&&run.flown()<=REACH_MAX,"distance "+run.flown());
                assertEquals(reach<13?1:reach<16?2:3,beats);
                assertEquals(beats,hulls,"boat check only at contact");
            }
    }

    @Test void tailContactExtendsTheSameGlideWithoutAnotherLaunch() {
        double[] ranges=new double[2];
        for(int blocked=0;blocked<2;blocked++) {
            boat=blocked==1;
            var run=flight(18,new Vec3(0,0,1));
            var at=new Vec3(4,top-2,4);
            var velocity=Vec3.ZERO;
            for(int tick=0;tick<90;tick++) {
                var step=run.next(sea,at,velocity,at.y<top,1);
                if(step==null) break;
                at=at.add(step.motion());
                velocity=step.velocity();
                if(boat) assertNull(step.splash());
            }
            assertTrue(run.airborne()&&at.y<top);
            ranges[blocked]=run.flown();
        }
        assertTrue(ranges[0]>ranges[1]+6);
    }

    @Test void waitForTheFluidFlagOnceButNeverFlyThroughAStuckSurface() {
        var at=new Vec3(0,top+SCULL_GAP+.00001,0);
        var run=flight(17,new Vec3(1,0,0));
        assertEquals(Vec3.ZERO,run.next(sea,at,Vec3.ZERO,true,1).motion());
        assertFalse(run.airborne());
        assertNotNull(run.next(sea,at,Vec3.ZERO,false,1));
        assertTrue(run.airborne());
        var stuck=flight(17,new Vec3(1,0,0));
        int ticks=0;
        while(ticks<30&&stuck.next(sea,at,Vec3.ZERO,true,1)!=null) ticks++;
        assertFalse(stuck.airborne());
        assertTrue(ticks<30);
    }

    @Test void aNeighbourAlreadyRisingJoinsWithoutASecondSchoolWake() {
        var first=aloft();
        var second=flight(17,new Vec3(1,0,0));
        var at=new Vec3(.2,top-.1,2);
        var rise=second.next(sea,at,Vec3.ZERO,true,1);
        assertTrue(first.leadsSchool()&&second.leadsSchool());
        second.joinSchool();
        assertNotNull(second.next(sea,at.add(rise.motion()),rise.velocity(),false,1));
        assertTrue(second.airborne());
        assertFalse(second.leadsSchool());
        assertTrue(first.leadsSchool());
    }

    @Test void aRunUpStopsForIceLowRoofsAndExcessDepthBeforeTheSchoolCanLaunch() {
        for(int y:new int[]{9,10,11,12}) {
            var run=flight(18,new Vec3(1,0,0));
            blocks.clear();
            blocks.put(new BlockPos(1,y,2),Blocks.ICE.defaultBlockState());
            assertNull(run.next(sea,new Vec3(1.2,8.1,2.3),Vec3.ZERO,true,1));
            assertFalse(run.airborne());
        }
        blocks.clear();
        var run=flight(18,new Vec3(1,0,0));
        assertNull(run.next(sea,new Vec3(1,top-6.2,2),Vec3.ZERO,true,1));
        assertFalse(run.airborne());
        assertEquals(0,hulls);
    }

    @Test void theNextColumnCanCloseDuringTheAscent() {
        var run=flight(17,new Vec3(1,0,0));
        var at=new Vec3(.7,8.5,2);
        var rise=run.next(sea,at,Vec3.ZERO,true,1);
        assertNotNull(rise);
        blocks.put(new BlockPos(1,11,2),Blocks.STONE.defaultBlockState());
        assertNull(run.next(sea,at.add(rise.motion()),rise.velocity(),true,1));
        assertFalse(run.airborne());
    }

    private FlyingFishFlight aloft() {
        var run=flight(18,new Vec3(1,0,0));
        var takeoff=run.next(sea,new Vec3(3,top+SCULL_GAP,4),Vec3.ZERO,false,1);
        assertNotNull(takeoff);
        assertTrue(run.airborne());
        return run;
    }

    private Step approach(FlyingFishFlight run) {
        // End of the stroke is in x=1. The lower lobe is still in x=0.
        return run.next(sea,new Vec3(.91,top+.10,1.3),new Vec3(.29,-.08,0),false,1);
    }

    @Test void checkBothTheTailAndTheLandingColumnAtTheirActualWaterHeight() {
        assertNotNull(approach(aloft()).splash());
        for(int x:new int[]{0,1}) for(var obstruction:new BlockState[]{
                Blocks.STONE.defaultBlockState(),Blocks.AIR.defaultBlockState(),
                Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,6),
                Blocks.KELP.defaultBlockState(),Blocks.LAVA.defaultBlockState()}) {
            blocks.clear();
            blocks.put(new BlockPos(x,10,1),obstruction);
            var step=approach(aloft());
            assertNull(step.splash());
            assertTrue(step.velocity().y<0);
        }
        assertEquals(1,hulls);
    }

    @Test void aDeckOrAnEarlyReturnToTheWaterCannotCauseAnotherKick() {
        boat=true;
        var run=aloft();
        var step=approach(run);
        assertNull(step.splash());
        assertTrue(step.velocity().y<0);
        assertEquals(1,hulls);
        int before=reads;
        assertNull(run.next(sea,new Vec3(1,10.5,1),step.velocity(),true,1));
        assertEquals(before,reads);
        assertEquals(1,hulls);
    }

    @Test void halfSubmergedWaterAndDryGapsUseTheRealFluidSurface() {
        var state=Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,4);
        blocks.put(new BlockPos(-3,10,0),state);
        double height=surface(sea,new Vec3(-2.2,11.1,.1),0);
        assertEquals(10+4D/9,height,.00001);
        assertTrue(Double.isNaN(surface(sea,new Vec3(-2.2,12.1,.1),0)));
    }

    @Test void neverProbeAnUnloadedRunUpAirPathOrTrailingTip() {
        var direction=new Vec3(1,0,0);
        missing=1;
        assertNull(flight(18,direction).next(sea,new Vec3(15.7,8,0),Vec3.ZERO,true,1));
        assertEquals(0,reads);
        var run=aloft();
        int before=reads;
        assertNull(run.next(sea,new Vec3(15.6,11,0),direction.scale(.3),false,1));
        assertEquals(before,reads);
        missing=-1;
        // An enlarged fish can have its tip over the previous chunk.
        var overEdge=aloft();
        var step=overEdge.next(sea,new Vec3(.37,top+.2,0),new Vec3(.2,-.12,0),false,2);
        assertNull(step.splash());
        assertEquals(0,hulls);
    }

    @Test void noBlockReadsOnTheClimbAndNoKickHighAboveWater() {
        var run=aloft();
        var up=new Vec3(.3,.1,0);
        int before=reads;
        var next=run.next(sea,new Vec3(4,11.5,0),up,false,1);
        assertNull(next.splash());
        assertEquals(before,reads);
        assertEquals(0,hulls);
        var high=run.next(sea,new Vec3(4,14.5,0),new Vec3(.3,-.12,0),false,1);
        assertNull(high.splash());
        assertEquals(0,hulls);
    }
}
