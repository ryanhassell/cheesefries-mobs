package org.realisticworldgen.fabric.fauna;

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
import static org.junit.jupiter.api.Assertions.*;

class SeahorseSnickTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final Vec3 eye=new Vec3(15.5,20.8,15.5);
    private final BlockPos blade=BlockPos.containing(eye);
    private final float aligned=-.5F*Mth.RAD_TO_DEG;
    private int reads,missing=-1;
    private Block support=Blocks.SEAGRASS,other=Blocks.WATER;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[0]!=missing;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4,"unloaded read");
                    reads++;
                    yield (p.equals(blade)?support:other).defaultBlockState();
                }
                default->throw new AssertionError(m);
            });

    @Test void anglesFollowTheHeldPoseAtEveryHeading() {
        for(int yaw=0;yaw<360;yaw+=45)for(int side=-3;side<=3;side++) {
            var direction=Vec3.directionFromRotation(0,yaw+(.5F-side*.17F)*Mth.RAD_TO_DEG);
            var event=SeahorseSnick.event(sea,eye,yaw,eye.add(direction.scale(.83)),.8F,.3F);
            assertTrue(SeahorseSnick.click(event));
            assertEquals(side*.17F,SeahorseSnick.turn(event),.001);
        }
        assertEquals(0,SeahorseSnick.turn(Seahorse.SNICK_EVENT));
        assertFalse(SeahorseSnick.click((byte)95));
        assertFalse(SeahorseSnick.click((byte)103));
    }

    @Test void distantRearAndAboveWaterTargetsNeverReadTheLevel() {
        for(var delta:new Vec3[]{new Vec3(0,0,-1),new Vec3(.8,0,.1),new Vec3(0,.36,.8),
                new Vec3(0,0,1.06),new Vec3(0,0,.2)})
            assertEquals(0,SeahorseSnick.event(sea,eye,aligned,eye.add(delta),.8F,.3F));
        assertEquals(0,reads);
        assertEquals(Seahorse.SNICK_EVENT,SeahorseSnick.event(sea,eye,aligned,eye.add(0,0,1.5),2,1));
    }

    @Test void allFourLivingAnchorsWorkAndLosingOneCancelsTheTurn() {
        var feet=eye.add(0,-.7,0);
        for(var plant:new Block[]{Blocks.SEAGRASS,Blocks.TALL_SEAGRASS,Blocks.KELP,Blocks.KELP_PLANT}) {
            support=plant;
            assertTrue(SeahorseSnick.anchored(sea,blade,feet));
            assertTrue(SeahorseSnick.event(sea,eye,aligned,eye.add(.4,0,.8),.8F,.3F)>Seahorse.SNICK_EVENT);
        }
        assertFalse(SeahorseSnick.anchored(sea,blade,feet.add(2,0,0)));
        support=Blocks.WATER;
        assertFalse(SeahorseSnick.anchored(sea,blade,feet));
        reads=0;
        missing=0;
        assertFalse(SeahorseSnick.anchored(sea,blade,feet));
        assertEquals(0,reads);
    }

    @Test void noClicksAimedThroughStoneAirOrMissingWater() {
        var cloud=eye.add(.55,0,.8);
        for(var blocker:new Block[]{Blocks.STONE,Blocks.AIR,Blocks.OAK_SLAB,Blocks.BUBBLE_COLUMN}) {
            other=blocker;
            assertEquals(0,SeahorseSnick.event(sea,eye,aligned,cloud,.8F,.3F));
        }
        other=Blocks.WATER;
        missing=1;
        assertEquals(0,SeahorseSnick.event(sea,eye,aligned,cloud,.8F,.3F));
        missing=-1;
        assertTrue(SeahorseSnick.event(sea,eye,aligned,cloud,.8F,.3F)>Seahorse.SNICK_EVENT);
    }

    @Test void greetingAlarmAndEndOfHoldKeepPriority() {
        assertTrue(SeahorseSnick.available(7,false,0,0,false));
        assertFalse(SeahorseSnick.available(6,false,0,0,false));
        assertFalse(SeahorseSnick.available(100,true,0,0,false));
        assertFalse(SeahorseSnick.available(100,false,1,0,false));
        assertFalse(SeahorseSnick.available(100,false,0,.3F,false));
        assertFalse(SeahorseSnick.available(100,false,0,0,true));
        for(var id:new String[]{"seahorse","brine_shrimp_swarm"})
            assertTrue(VanillaHabitats.accepts(id,"warm_ocean"));
    }
}
