package org.realisticworldgen.fabric;

import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WhaleReplyTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final Vec3 FEET=new Vec3(7.5,60,7.5), SWIM=new Vec3(0,0,.1);
    private static final Vec3 LEFT=FEET.add(26,-1,0), RIGHT=FEET.add(-26,-1,0);
    private int missing=Integer.MAX_VALUE,reads;
    private BlockPos barrier;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt"->(((BlockPos)args[0]).getX()>>4)!=missing;
                case "canSeeSky"->true;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4);
                    reads++;
                    if(p.equals(barrier))yield (p.getY()==64?Blocks.ICE:Blocks.BRAIN_CORAL_BLOCK).defaultBlockState();
                    yield (p.getY()>63?Blocks.AIR:Blocks.WATER).defaultBlockState();
                }
                default->throw new AssertionError(m);
            });

    @Test void bothBroadsideBearingsStayReachableAcrossTheDelay() {
        for(int yaw=0;yaw<360;yaw+=15)for(int side:new int[]{-1,1}) {
            var forward=Vec3.directionFromRotation(0,yaw);
            var site=FEET.add(forward.z*side*26,-1,-forward.x*side*26);
            var drift=forward.scale(.1);
            for(int t:new int[]{0,32,55}) {
                var at=FEET.add(drift.scale(t));
                assertEquals(side>0,WhaleReply.left(site.subtract(at),yaw));
                reads=0;
                assertTrue(WhaleReply.open(sea,site,at,drift,yaw));
                assertTrue(reads<=102);
            }
        }
    }

    @Test void onlyThePaddleFacingTheSplashNeedsToClearIce() {
        barrier=new BlockPos(10,64,11);
        assertFalse(WhaleReply.open(sea,LEFT,FEET,SWIM,0));
        assertTrue(WhaleReply.open(sea,RIGHT,FEET,SWIM,0));
        barrier=new BlockPos(3,62,14);
        assertTrue(WhaleReply.open(sea,LEFT,FEET,SWIM,0));
        assertFalse(WhaleReply.open(sea,RIGHT,FEET,SWIM,0));
        assertTrue(WhaleReply.left(LEFT.subtract(FEET),0));
        assertFalse(WhaleReply.left(LEFT.subtract(FEET),180));
    }

    @Test void doNotAnswerAcrossAReefAnIceBridgeOrAnUnloadedGap() {
        assertTrue(WhaleReply.open(sea,LEFT,FEET,SWIM,0));
        for(int y:new int[]{63,64}) {
            barrier=new BlockPos(21,y,7);
            assertFalse(WhaleReply.open(sea,LEFT,FEET,SWIM,0));
        }
        barrier=null;
        missing=1; // the splash and responder are both loaded
        assertFalse(WhaleReply.open(sea,LEFT,FEET,SWIM,0));
        missing=0;
        reads=0;
        assertFalse(WhaleReply.open(sea,LEFT,FEET,SWIM,0));
        assertEquals(0,reads);
    }

    @Test void aReplyRequiresAnAdultStillOnCourseOnceTheSplashArrives() {
        assertFalse(WhaleReply.candidate(true,1,false));
        assertFalse(WhaleReply.candidate(false,.85F,false));
        assertFalse(WhaleReply.candidate(false,1,true));
        assertTrue(WhaleReply.candidate(false,1,false));
        var reply=new WhaleReply(LEFT,1055);
        assertTrue(reply.waiting(1054,true));
        assertTrue(reply.waiting(1055,true));
        assertFalse(reply.waiting(1055,false));
        assertFalse(reply.waiting(1056,true));
        assertFalse(WhaleReply.open(sea,LEFT,FEET,SWIM.add(0,-.02,0),0));
        assertFalse(WhaleReply.open(sea,LEFT,FEET,SWIM.add(.06,0,0),0));
        for(var invalid:new Vec3[]{FEET.add(48,-1,0),FEET.add(6,-1,0),LEFT.add(0,-4,0)})
            assertFalse(WhaleReply.open(sea,invalid,FEET,SWIM,0));
        assertEquals(0,reads);
        assertFalse(WhaleReply.open(sea,LEFT,FEET.add(0,-1,0),SWIM,0));
    }
}
