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
import org.realisticworldgen.fabric.OrcaFamilyRoll.Swim;
import org.realisticworldgen.fabric.mob.SwimControl;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.OrcaFamilyRoll.*;

class OrcaWakeTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final Vec3 feet=new Vec3(8.5,10.3,16.5),f=new Vec3(0,0,1),v=f.scale(.22);
    private final Swim adult=new Swim(feet,f,v),young=new Swim(feet.add(0,0,-12),f,v);
    private BlockPos rock=BlockPos.containing(flank(feet,0,1)),extra;
    private Block obstruction=Blocks.ICE;
    private int reads,missing=Integer.MAX_VALUE;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "getMinY"->-64;
                case "getMaxY"->319;
                case "hasChunkAt","hasChunksAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[1]!=missing;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getZ()>>4);
                    reads++;
                    yield (p.equals(extra)?obstruction:p.equals(rock)?Blocks.STONE:Blocks.WATER).defaultBlockState();
                }
                default->throw new AssertionError(m);
            });

    private Vec3 follow(OrcaWake child,long now,OrcaWake cow,boolean ready,Swim calf) {
        return child.step(sea,now,7,cow,ready,1,adult,calf,flank(feet,0,1),false);
    }

    @Test void passASingleFixedSpurThenFanOutBeforeClosingOnTheSameShoulder() {
        for(int side:new int[]{-1,1}) for(double speed:new double[]{.18,.30}) {
            var child=new OrcaWake();
            var cow=new OrcaWake();
            var at=young.feet();
            var velocity=f.scale(speed*SwimControl.DRAG);
            float yaw=0;
            rock=BlockPos.containing(flank(feet,0,side));
            boolean rejoined=false;
            for(int tick=0;tick<OrcaWake.LIMIT;tick++) {
                var lead=feet.add(f.scale(speed*tick));
                var shoulder=flank(lead,0,side);
                boolean open=openFlank(sea,at,shoulder,.95F,.95F);
                int before=reads;
                var dest=child.step(sea,tick,7,cow,true,side,new Swim(lead,f,f.scale(speed*SwimControl.DRAG)),
                        new Swim(at,Vec3.directionFromRotation(0,yaw),velocity),shoulder,open);
                assertNotNull(dest,"tick "+tick+" at "+at+" speed "+speed);
                assertTrue(reads-before<=1250);
                assertEquals(at.y,dest.y,1e-6);
                if(!child.active()) {
                    assertEquals(shoulder,dest);
                    assertTrue(side*(at.x-lead.x)>=2.9);
                    rejoined=true;
                    break;
                }
                assertTrue(lead.z-dest.z>=8&&lead.z-at.z>=8);
                if(at.z<rock.getZ()+1) assertTrue(Math.abs(dest.x-lead.x)<1);
                var d=dest.subtract(at);
                if(d.length()>=SwimControl.ARRIVED) {
                    float bearing=(float)(Mth.atan2(d.z,d.x)*Mth.RAD_TO_DEG)-90;
                    yaw+=Math.clamp(Mth.wrapDegrees(bearing-yaw),-12,12);
                    velocity=velocity.add(Vec3.directionFromRotation(0,yaw).scale(.021*1.1*Orca.SWIM_SPEED));
                }
                at=at.add(velocity);
                velocity=velocity.scale(SwimControl.DRAG);
            }
            assertTrue(rejoined);
        }
    }

    @Test void iceAboveSandBelowAirPocketOrUnloadedEdgeBreaksTheOrder() {
        for(var p:new BlockPos[]{new BlockPos(8,9,4),new BlockPos(8,12,4),
                new BlockPos(8,10,1),new BlockPos(8,8,16),new BlockPos(8,14,16)})
            for(var block:new Block[]{Blocks.ICE,Blocks.SAND,Blocks.AIR}) {
                var child=new OrcaWake();
                var cow=new OrcaWake();
                extra=null;
                assertNotNull(follow(child,0,cow,true,young));
                obstruction=block;
                extra=p;
                assertNull(follow(child,1,cow,true,young),p.toString());
                assertFalse(child.active());
            }
        extra=null;
        missing=0;
        assertNull(follow(new OrcaWake(),0,new OrcaWake(),true,young));
        missing=1;
        assertNull(follow(new OrcaWake(),0,new OrcaWake(),true,young));
    }

    @Test void noWakeForAirGapsWrongSideFastApproachesOrTheOrdinaryFlank() {
        for(var calf:new Swim[]{new Swim(feet.add(0,0,-7),f,v),new Swim(feet.add(-2,0,-12),f,v),
                new Swim(young.feet().add(0,1,0),f,v),new Swim(young.feet(),f,v.scale(2)),
                new Swim(young.feet(),f.reverse(),v),new Swim(young.feet(),f,v.add(0,.08,0))})
            assertNull(follow(new OrcaWake(),0,new OrcaWake(),true,calf));
        assertNull(new OrcaWake().step(sea,0,7,new OrcaWake(),true,1,adult,young,flank(feet,0,1),true));
        assertEquals(0,reads);
        obstruction=Blocks.AIR;
        extra=rock;
        assertNull(follow(new OrcaWake(),0,new OrcaWake(),true,young));
        rock=null;
        extra=null;
        assertNull(follow(new OrcaWake(),0,new OrcaWake(),true,young));
    }

    @Test void breathFeedingFamilyAndBreakoffHavePriorityWithoutTerrainReads() {
        for(var work:Orca.Work.values())
            assertEquals(work==Orca.Work.CRUISE,OrcaWake.available(work,true,false,false,false));
        for(int flag=0;flag<4;flag++) {
            var child=new OrcaWake();
            var cow=new OrcaWake();
            assertNotNull(follow(child,0,cow,true,young));
            int before=reads;
            boolean ready=OrcaWake.available(Orca.Work.CRUISE,flag!=0,flag==1,flag==2,flag==3);
            assertNull(follow(child,1,cow,ready,young));
            assertFalse(child.active());
            assertNull(follow(child,2,cow,true,young));
            assertEquals(before,reads);
        }
    }

    @Test void oneCalfAtATimeWithNoStaleReservationOrReparenting() {
        var child=new OrcaWake();
        var cow=new OrcaWake();
        var other=new OrcaWake();
        assertNotNull(follow(child,12,cow,true,young));
        for(int tick=12;tick<=13;tick++)
            assertNull(other.step(sea,tick,8,cow,true,1,adult,young,flank(feet,0,1),false));
        assertNull(follow(child,13,new OrcaWake(),true,young));
        assertNotNull(other.step(sea,14,8,cow,true,1,adult,young,flank(feet,0,1),false));
        assertNull(other.step(sea,16,8,cow,true,1,adult,young,flank(feet,0,1),false));
        assertFalse(other.active());
    }

    @Test void aNewObstructionMidTurnCancelsInsteadOfCuttingAcrossTheTail() {
        var child=new OrcaWake();
        var cow=new OrcaWake();
        assertNotNull(follow(child,0,cow,true,young));
        rock=null;
        for(int t=1;t<=4;t++) {
            var move=child.step(sea,t,7,cow,true,1,adult,young,flank(feet,0,1),true);
            assertEquals(t==4?Orca.FLANK:0,move.x-feet.x,.0001);
        }
        extra=new BlockPos(11,12,10);
        assertNull(child.step(sea,5,7,cow,true,1,adult,young,flank(feet,0,1),true));
        assertFalse(child.active());
    }

    @Test void longWallTimesOutAndWaitsBeforeReentry() {
        var child=new OrcaWake();
        var cow=new OrcaWake();
        for(int i=0;i<OrcaWake.LIMIT;i++) assertNotNull(follow(child,i,cow,true,young));
        assertNull(follow(child,OrcaWake.LIMIT,cow,true,young));
        assertNull(follow(child,OrcaWake.LIMIT+12,cow,true,young));
        assertNotNull(follow(child,OrcaWake.LIMIT+OrcaWake.REST,cow,true,young));
    }
}
