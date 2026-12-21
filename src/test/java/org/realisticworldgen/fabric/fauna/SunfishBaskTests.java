package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SunfishBaskTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final PelagicWater water=new PelagicWater(s->s.is(Fluids.WATER));
    private static final Vec3 START=new Vec3(8.5,59.5,8.5);
    private static final BlockPos TOP=new BlockPos(8,64,8);
    private final Map<BlockPos,Block> blocks=new HashMap<>();
    private int missing=Integer.MIN_VALUE,reads;
    private boolean dark;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "getMinY"->-64;
                case "getHeight"->384;
                case "hasChunk"->(int)args[0]!=missing;
                case "getBlockState","canSeeSky"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4,"access to unavailable column");
                    reads++;
                    if(m.getName().equals("canSeeSky"))yield !dark&&p.getY()>=64;
                    yield blocks.getOrDefault(p,p.getY()>=64?Blocks.AIR:Blocks.WATER).defaultBlockState();
                }
                default->{
                    if(m.isDefault())yield InvocationHandler.invokeDefault(proxy,m,args);
                    throw new AssertionError(m);
                }
            });

    private SunfishBask.Course course(SunfishBask b,long t) {
        return b.step(sea,water,t,true,Integer.MIN_VALUE,START,Vec3.ZERO,0);
    }

    @Test void crossAloneMissesADiagonalFinObstruction() {
        for(var p:new BlockPos[]{TOP.east().south().below(),TOP.north().west(),TOP.north().east().above()}) {
            blocks.clear();
            blocks.put(p,Blocks.PACKED_ICE);
            assertEquals(64,Sunfish.surface(sea,BlockPos.containing(START),water));
            assertEquals(Integer.MIN_VALUE,SunfishBask.surface(sea,START,water));
        }
        blocks.clear();
        assertEquals(64,SunfishBask.surface(sea,START,water));
    }

    @Test void turnBeneathTheIceThenFinFirstIntoTheOnlyOpenLane() {
        for(Direction exit:Direction.Plane.HORIZONTAL) {
            blocks.clear();
            blocks.put(TOP.below(),Blocks.ICE);
            for(Direction dir:Direction.Plane.HORIZONTAL)if(dir!=exit)
                blocks.put(TOP.relative(dir,4).below(),Blocks.PACKED_ICE);
            Vec3 p=START,v=Vec3.ZERO;
            float yaw=0;
            var b=new SunfishBask();
            int still=0,display=0,firstFin=0,firstRoll=0;
            for(int t=1;t<=180;t++) {
                int top=SunfishBask.surface(sea,p,water);
                var order=b.step(sea,water,t,true,top,p,v,yaw);
                double speed,rise;
                if(order!=null) {
                    assertEquals(0,display);
                    assertEquals(START.y,p.y,.001);
                    yaw=Mth.approachDegrees(yaw,order.bearing(),7);
                    speed=order.speed();
                    rise=0;
                } else {
                    assertEquals(64,top,"no valid handoff to ascent");
                    double error=top-1.06-p.y;
                    still=Math.abs(error)<.18?still+1:0;
                    if(still==1)firstFin=t;
                    display=Math.clamp(display+(still>=24?3:-4),0,100);
                    if(display>0&&firstRoll==0)firstRoll=t;
                    speed=still>0?.001:.018;
                    rise=Math.clamp(error*.18,-.09,.15);
                }
                // PelagicFish.swim and travelInWater, including vertical edge guard.
                if(rise>0&&p.y+.25>=64)rise=0;
                v=v.lerp(PelagicFish.forward(yaw).scale(speed).add(0,rise,0),.32);
                p=p.add(v);
                v=v.scale(.96);
            }
            assertFalse(b.active());
            assertTrue(firstFin>30&&firstRoll-firstFin==23);
            assertEquals(100,display);
            assertTrue(p.subtract(START).dot(Vec3.atLowerCornerOf(exit.getUnitVec3i()))>3.5);
            assertEquals(62.94,p.y,.02);
        }
    }

    @Test void noSearchDuringOrdinaryAscentAtNightOrWhileDisturbed() {
        var b=new SunfishBask();
        assertFalse(SunfishBask.daylight(899,0,false));
        assertFalse(SunfishBask.daylight(10901,0,false));
        assertFalse(SunfishBask.daylight(6000,0,true));
        assertFalse(SunfishBask.daylight(6000,180,false));
        assertTrue(SunfishBask.daylight(6000,0,false));
        assertNull(b.step(sea,water,0,true,64,START,Vec3.ZERO,0));
        assertNull(b.step(sea,water,1,false,Integer.MIN_VALUE,START,Vec3.ZERO,0));
        assertEquals(0,reads);
    }

    @Test void releaseOnDiverWeatherKnockbackMissedTickIceOrLossOfSky() {
        for(int i=0;i<7;i++) {
            blocks.clear();
            blocks.put(TOP.below(),Blocks.ICE);
            dark=false;
            var b=new SunfishBask();
            assertNotNull(course(b,10));
            if(i==3)blocks.put(TOP.south(4).east().below(),Blocks.ICE);
            if(i==4)dark=true;
            if(i==5)blocks.put(TOP.south().below(4),Blocks.STONE);
            var motion=i==1?new Vec3(.4,0,0):Vec3.ZERO;
            var p=i==6?START.add(0,0,-2):START;
            assertNull(b.step(sea,water,i==2?12:11,i!=0,Integer.MIN_VALUE,p,motion,0));
            assertFalse(b.active());
            reads=0;
            assertNull(course(b,20));
            assertEquals(0,reads);
        }
    }

    @Test void noPassageAcrossSolidReefAndNoRepeatedProbingOfAClosedShelf() {
        for(Direction d:Direction.Plane.HORIZONTAL)
            blocks.put(TOP.relative(d,2).below(5),Blocks.BRAIN_CORAL_BLOCK);
        blocks.put(TOP.below(),Blocks.ICE);
        var b=new SunfishBask();
        assertNull(course(b,1));
        assertFalse(b.active());
        blocks.clear();
        blocks.put(TOP.below(),Blocks.ICE);
        reads=0;
        for(int t=2;t<=40;t++)assertNull(course(b,t));
        assertEquals(0,reads);
        assertNotNull(course(b,41));
        for(int t=42;t<=120;t++)assertNotNull(course(b,t));
        assertNull(course(b,121));
        assertFalse(b.active());
    }

    @Test void plansAndActiveLanesRespectMissingChunksAtBothSeams() {
        for(int sign:new int[]{-1,1}) {
            var p=new Vec3(13.5*sign,59.5,8.5);
            var top=BlockPos.containing(p).atY(64);
            blocks.clear();
            blocks.put(top.below(),Blocks.ICE);
            missing=Integer.MIN_VALUE;
            var b=new SunfishBask();
            assertNotNull(b.step(sea,water,1,true,Integer.MIN_VALUE,p,Vec3.ZERO,-90*sign));
            missing=sign==1?1:-2;
            assertNull(b.step(sea,water,2,true,Integer.MIN_VALUE,p,Vec3.ZERO,-90*sign));
            assertFalse(b.active());
            var alternate=new SunfishBask().step(sea,water,3,true,Integer.MIN_VALUE,p,Vec3.ZERO,-90*sign);
            assertNotNull(alternate);
            assertEquals(0,alternate.speed());
        }
    }
    @Test void abortWhenTheExitShaftIsPluggedAboveTheSwimmerButBelowTheFinCheck() {
        var b=new SunfishBask();
        var deep=START.add(0,-3,0);
        blocks.put(TOP.below(),Blocks.ICE);
        assertNotNull(b.step(sea,water,1,true,Integer.MIN_VALUE,deep,Vec3.ZERO,0));
        blocks.put(TOP.south(4).east().below(4),Blocks.BRAIN_CORAL_BLOCK);
        assertNull(b.step(sea,water,2,true,Integer.MIN_VALUE,deep,Vec3.ZERO,0));
        assertFalse(b.active());
        assertEquals(Integer.MIN_VALUE,SunfishBask.surface(sea,deep.add(0,0,4),water));
    }
}
