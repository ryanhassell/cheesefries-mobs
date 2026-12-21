package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.SwimControl;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.BelugaFlankGoal.*;

class BelugaFlankTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final Vec3 ADULT=new Vec3(14.5,60,7.5), CALF=ADULT.add(1.6,.28,-.55);
    private int reads;
    private boolean loaded=true;
    private BlockPos obstruction;
    private BlockState change;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->switch(method.getName()) {
                case "hasChunk"->loaded||(int)args[0]<1;
                case "getBlockState"->{
                    reads++;
                    var p=(BlockPos)args[0];
                    assertTrue(loaded||p.getX()<16);
                    yield p.equals(obstruction)?change:Blocks.WATER.defaultBlockState();
                }
                default->throw new AssertionError(method);
            });

    @Test void theCalfClosesAndMatchesPaceWithoutCuttingThroughTheAdult() {
        // Joined71 SwimControl in level water, including its 10 degree turn,
        // unit forward input, move before drag, and .35 arrival radius.
        for(int h=0;h<360;h+=30)for(int side:new int[]{-1,1})for(double pace:new double[]{.07,.13,.2}) {
            var f=Vec3.directionFromRotation(0,h);
            var lead=ADULT;
            var drift=f.scale(pace);
            var at=lead.add(f.z*side*2.45,.28,-f.x*side*2.45).subtract(f.scale(1.8));
            var velocity=drift;
            float yaw=h;
            for(int t=0;t<LENGTH;t++) {
                var order=steer(at,velocity,yaw,lead,drift,h,side);
                assertNotNull(order,"heading "+h+" speed "+pace+" tick "+t);
                assertTrue(order.speed()>0&&order.speed()<=1.2);
                var dir=order.aim().subtract(at);
                assertTrue(dir.length()>SwimControl.ARRIVED);
                float desired=(float)(Mth.atan2(dir.z,dir.x)*Mth.RAD_TO_DEG)-90;
                yaw+=Math.clamp(Mth.wrapDegrees(desired-yaw),-10,10);
                velocity=velocity.add(Vec3.directionFromRotation(0,yaw)
                        .scale(order.speed()*SwimControl.factor(Beluga.SWIM_TOP,Beluga.SWIM_SPEED)));
                at=at.add(velocity);
                velocity=velocity.scale(SwimControl.DRAG);
                lead=lead.add(drift.scale(1/SwimControl.DRAG));
                double width=lateral(at.subtract(lead),f)*side;
                assertTrue(width>1.3);
                if(t>=48) {
                    assertEquals(1.55,width,.16);
                    assertEquals(-.55,at.subtract(lead).dot(f),.18);
                    assertTrue(velocity.distanceTo(drift)<.02);
                }
            }
        }
    }

    @Test void iceStoneWaterloggedAndMissingLanesCannotBeUsed() {
        var swim=new Vec3(0,0,.12);
        var aim=steer(CALF,swim,0,ADULT,swim,0,1).aim();
        assertTrue(clear(sea,CALF,ADULT,aim));
        obstruction=new BlockPos(15,60,7);
        for(var state:new BlockState[]{Blocks.AIR.defaultBlockState(),Blocks.STONE.defaultBlockState(),
                Blocks.ICE.defaultBlockState(),Blocks.OAK_SLAB.defaultBlockState()
                .setValue(net.minecraft.world.level.block.SlabBlock.WATERLOGGED,true),
                Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,2)}) {
            change=state;
            assertFalse(clear(sea,CALF,ADULT,aim));
        }
        loaded=false;
        reads=0;
        assertFalse(clear(sea,CALF,ADULT,aim));
        assertEquals(0,reads);
    }

    @Test void turningDivingOrDriftingAcrossTheFlankEndsTheOrder() {
        var swim=new Vec3(0,0,.12);
        assertNull(steer(CALF,swim,0,ADULT,swim,0,-1));
        assertNull(steer(CALF,swim,100,ADULT,swim,0,1));
        for(var drift:new Vec3[]{Vec3.ZERO,swim.add(.05,0,0),swim.add(0,-.04,0),swim.scale(2)})
            assertNull(steer(CALF,swim,0,ADULT,drift,0,1));
        for(var shift:new Vec3[]{new Vec3(0,1,0),new Vec3(0,0,2),new Vec3(-1,0,0),new Vec3(2,0,0)})
            assertNull(steer(CALF.add(shift),swim,0,ADULT,swim,0,1));
        assertNull(steer(CALF,swim.add(0,.1,0),0,ADULT,swim,0,1));
        assertNull(steer(CALF,swim.add(-.09,0,0),0,ADULT,swim,0,1));
    }

    @Test void aBreathOrEscapeOrderSurvivesCleanup() {
        var order=new Order(CALF,.85);
        assertTrue(order.owns(CALF.x,CALF.y,CALF.z,.85));
        assertFalse(order.owns(CALF.x,CALF.y+1,CALF.z,.85));
        assertFalse(order.owns(CALF.x,CALF.y,CALF.z,1.4));
    }
}
