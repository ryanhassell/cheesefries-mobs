package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AlbatrossLaunchTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final Vec3 feet=new Vec3(15.5,63.61,8.5);
    private final Vec3 east=new Vec3(1,0,0);
    private final AlbatrossLaunch launch=new AlbatrossLaunch(5,63,100);
    private int reads;
    private boolean missing;
    private BlockPos changed;
    private BlockState replacement;
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "getChunkForCollisions"->proxy;
                case "getEntityCollisions"->java.util.List.of();
                case "hasChunk"->!missing||(int)args[0]!=1;
                case "getMinY"->-64;
                case "getHeight"->384;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertFalse(missing&&p.getX()>=16);
                    reads++;
                    yield p.equals(changed)?replacement:(p.getY()<=63?Blocks.WATER:Blocks.AIR).defaultBlockState();
                }
                default->{
                    if(m.isDefault())yield InvocationHandler.invokeDefault(proxy,m,args);
                    throw new AssertionError(m);
                }
            });

    @Test void requiresOccupiedBoatAndCalmWaterDeparture() {
        assertTrue(AlbatrossLaunch.ready(true,true,13*13));
        assertFalse(AlbatrossLaunch.ready(false,true,13*13));
        assertFalse(AlbatrossLaunch.ready(true,false,13*13));
        assertFalse(AlbatrossLaunch.ready(true,true,6*6));
        assertFalse(AlbatrossLaunch.ready(true,true,33*33));
    }

    @Test void floatBeforeOpeningTheWingsButNeverWaitIndefinitely() {
        double depth=.85;
        int t=0;
        while(t<20&&AlbatrossLaunch.rising(depth,t)) {
            depth-=.054;
            t++;
        }
        assertTrue(t>0&&t<12&&depth<=.28);
        assertFalse(AlbatrossLaunch.rising(.85,12));
        assertNull(launch.step(level,feet.add(0,-.3,0),east,5,1,100));
        assertEquals(0,reads);
    }

    @Test void bothWindDirectionsAndStillAirJoinTheOrdinaryCircuit() {
        for(int i=0;i<16;i++)for(int sign:new int[]{-1,1})for(double depth:new double[]{.04,.16,.28}) {
            var radial=Vec3.directionFromRotation(0,i*22.5F);
            var crosswind=new Vec3(-radial.z*sign,0,radial.x*sign).scale(7);
            assertEquals(sign,AlbatrossLaunch.side(radial,Vec3.ZERO,sign));
            int side=AlbatrossLaunch.side(radial,crosswind,sign);
            assertEquals(-sign,side);
            Vec3 boat=feet.subtract(radial.scale(13));
            Vec3 at=new Vec3(feet.x,63+8D/9-depth,feet.z);
            Vec3 prior=null;
            reads=0;
            int expected=0;
            for(int t=1;t<=AlbatrossLaunch.RUN;t++) {
                var delta=at.subtract(boat).multiply(1,0,1);
                var path=Albatross.course(delta.normalize(),delta.length(),side);
                if(prior==null)assertTrue(path.dot(crosswind)<-6.9);
                else assertTrue(path.dot(prior)>.998);
                var a=BlockPos.containing(at);
                var b=BlockPos.containing(at.add(path.scale(1.5)));
                expected+=3*(1+Math.abs(a.getX()-b.getX()))*(1+Math.abs(a.getZ()-b.getZ()));
                var v=launch.step(level,at,path,5,t,99+t);
                assertNotNull(v);
                assertEquals(.055+.012*t,v.horizontalDistance(),1e-6);
                at=at.add(v);
                if(t>=10&&t<=18)assertEquals(63.61,at.y,.02);
                assertTrue(at.y<64);
                prior=path;
            }
            assertTrue(at.subtract(feet).horizontalDistance()>3.5);
            assertEquals(63.89,at.y,.002);
            assertTrue(Albatross.Flight.needsStroke(7,at.y-boat.y,21));
            assertEquals(expected,reads);
            assertNull(launch.step(level,at,prior,5,21,120));
            assertEquals(expected,reads);
        }
    }

    @Test void aPassingBoatCanContinueMovingAsTheBirdAccelerates() {
        for(int side:new int[]{-1,1}) {
            var at=feet;
            var boat=feet.add(-14,0,0);
            for(int t=1;t<=20;t++) {
                boat=boat.add(.08,0,.32);
                var radial=at.subtract(boat).multiply(1,0,1);
                assertTrue(AlbatrossLaunch.ready(true,true,radial.lengthSqr()));
                var course=Albatross.course(radial.normalize(),radial.length(),side);
                var stride=launch.step(level,at,course,5,t,99+t);
                assertNotNull(stride);
                at=at.add(stride);
            }
            assertTrue(at.distanceTo(feet)>3);
        }
    }

    @Test void interruptionsAndMissingChunksRequireNoWaterReads() {
        assertNull(launch.step(level,feet,east,6,4,103));
        assertNull(launch.step(level,feet,east,5,4,104));
        assertNull(launch.step(level,feet.add(0,1,0),east,5,4,103));
        missing=true;
        assertNull(launch.step(level,feet,east,5,4,103));
        assertEquals(0,reads);
    }

    @Test void theNextStrideNeedsWaterDepthAndOpenAirAndRoomForBothWings() {
        assertNotNull(launch.step(level,feet,east,5,1,100));
        changed=BlockPos.containing(feet.add(1.5,0,0));
        for(var state:new BlockState[]{Blocks.ICE.defaultBlockState(),Blocks.AIR.defaultBlockState(),
                Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,2)}) {
            replacement=state;
            assertNull(launch.step(level,feet,east,5,2,101));
        }
        replacement=Blocks.STONE.defaultBlockState();
        changed=changed.below();
        assertNull(launch.step(level,feet,east,5,2,101));
        changed=changed.above(2);
        assertNull(launch.step(level,feet,east,5,2,101));
        var body=new AABB(feet,feet.add(0,.62,0)).inflate(.44,0,.44);
        var sweep=AlbatrossLaunch.sweep(body,east);
        for(int side:new int[]{-1,1}) {
            var spar=feet.add(1.5,1,side*1.6);
            assertFalse(body.contains(spar));
            assertTrue(sweep.contains(spar));
        }
    }

    @Test void gapsBetweenTheTwoEndsOfAStrideStopTheRun() {
        changed=new BlockPos(16,63,8); // feet 15.5, next stride 17.0
        replacement=Blocks.AIR.defaultBlockState();
        assertNull(launch.step(level,feet,east,5,1,100));
        changed=changed.below();
        replacement=Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,3);
        assertNull(launch.step(level,feet,east,5,1,100));
        changed=changed.above(2);
        replacement=Blocks.LILY_PAD.defaultBlockState();
        assertNull(launch.step(level,feet,east,5,1,100));
        var diagonal=new Vec3(1,0,1).normalize();
        assertNull(launch.step(level,feet,diagonal,5,1,100));
        changed=changed.south();
        assertNotNull(launch.step(level,feet,east,5,1,100));
    }

    @Test void vanillaBlockShapesCheckBothVerticalAndWingClearance() {
        var body=new AABB(feet,feet.add(0,.62,0)).inflate(.44,0,.44);
        var sweep=AlbatrossLaunch.sweep(body,east);
        assertTrue(level.noCollision(sweep));
        replacement=Blocks.STONE.defaultBlockState();
        for(int dz:new int[]{-2,0,2}) {
            changed=new BlockPos(16,66,8+dz);
            assertTrue(level.noCollision(body));
            assertFalse(level.noCollision(sweep));
            changed=changed.above();
            assertTrue(level.noCollision(sweep));
        }
        changed=new BlockPos(15,65,8);
        assertFalse(level.noCollision(body.expandTowards(0,2,0)));
        assertFalse(level.noCollision(sweep));
    }

    @Test void aPassingRowerWinsOverEmptyBoatsInEitherOrder() {
        assertTrue(Albatross.preferBoat(13*13,true,3*3,false));
        assertFalse(Albatross.preferBoat(3*3,false,13*13,true));
        for(boolean piloted:new boolean[]{false,true}) {
            assertTrue(Albatross.preferBoat(12*12,piloted,13*13,piloted));
            assertFalse(Albatross.preferBoat(15*15,piloted,13*13,piloted));
            assertFalse(Albatross.preferBoat(32*32,true,13*13,piloted));
        }
        assertFalse(AlbatrossLaunch.ready(true,true,6*6));
    }
}
