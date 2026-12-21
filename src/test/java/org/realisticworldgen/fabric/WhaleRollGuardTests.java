package org.realisticworldgen.fabric;

import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.LungeGoal.Phase;
import static org.junit.jupiter.api.Assertions.*;

class WhaleRollGuardTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final Vec3 FEET=new Vec3(7.5,60,7.5),SWIM=new Vec3(0,0,.1);
    private int missing=Integer.MAX_VALUE,reads;
    private boolean sky=true;
    private BlockPos change;
    private BlockState obstacle;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt"->(((BlockPos)args[0]).getX()>>4)!=missing;
                case "canSeeSky"->sky;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    reads++;
                    assertNotEquals(missing,p.getX()>>4);
                    if(p.equals(change))yield obstacle;
                    yield (p.getY()>63?Blocks.AIR:p.getY()<42?Blocks.SAND:Blocks.WATER).defaultBlockState();
                }
                default->throw new AssertionError(m);
            });

    @Test void onlyAdvanceTheRegularClockNearTheEndOfItsInterval() {
        int checks=0;
        for(int left=Whale.ROLL_EVERY*2;left>0;left--) {
            if(Whale.surfaceWindow(left))checks++;
            if(left<60||left>180)assertFalse(Whale.surfaceWindow(left));
        }
        assertEquals(7,checks);
        assertFalse(Whale.surfaceWindow(0));
    }

    @Test void swimmingAlongAnOpenSurfaceRequiresBothPaddleSites() {
        for(int angle=0;angle<360;angle+=15)
            assertTrue(Whale.surfaceLane(sea,FEET,Vec3.directionFromRotation(0,angle).scale(.1),angle));
        assertFalse(Whale.surfaceLane(sea,FEET.add(0,-1,0),SWIM,0));
        assertFalse(Whale.surfaceLane(sea,FEET.add(0,1,0),SWIM,0));
        change=new BlockPos(4,64,11);
        obstacle=Blocks.ICE.defaultBlockState();
        assertFalse(Whale.surfaceLane(sea,FEET,SWIM,0));
        change=new BlockPos(3,62,14);
        obstacle=Blocks.TUBE_CORAL_BLOCK.defaultBlockState();
        assertFalse(Whale.surfaceLane(sea,FEET,SWIM,0));
        change=null;
        sky=false;
        assertFalse(Whale.surfaceLane(sea,FEET,SWIM,0));
    }

    @Test void divingTurningAndMissingChunksStopBeforeAnyBlockRead() {
        for(var v:new Vec3[]{Vec3.ZERO,SWIM.scale(-1),SWIM.scale(2),SWIM.add(.06,0,0),SWIM.add(0,-.02,0)})
            assertFalse(Whale.surfaceLane(sea,FEET,v,0));
        missing=-1;
        assertFalse(Whale.surfaceLane(sea,new Vec3(3.5,60,7.5),SWIM,0));
        assertEquals(0,reads);
    }

    @Test void theFirstAlarmTickOrBreathDueStopsTheDisplay() {
        assertTrue(Whale.rollAllowed(true,0,false,.29F,false,Phase.NONE));
        assertFalse(Whale.rollAllowed(false,0,false,0,false,Phase.NONE));
        assertFalse(Whale.rollAllowed(true,1,false,0,false,Phase.NONE));
        assertFalse(Whale.rollAllowed(true,0,true,0,false,Phase.NONE));
        assertFalse(Whale.rollAllowed(true,0,false,.3F,false,Phase.NONE));
        assertFalse(Whale.rollAllowed(true,0,false,0,true,Phase.NONE));
        for(var phase:Phase.values())
            assertEquals(phase==Phase.NONE,Whale.rollAllowed(true,0,false,0,false,phase));
    }
}
