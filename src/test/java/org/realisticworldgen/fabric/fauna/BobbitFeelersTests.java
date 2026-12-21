package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BobbitFeelersTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final Vec3 hole=new Vec3(15.5,20,8.5);
    private final Vec3 fish=hole.add(.8,.38,0),across=new Vec3(0,0,.075);
    private final BobbitFeelers pulse=new BobbitFeelers();
    private int missing=-1,reads;
    private BlockPos stone;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt","hasChunksAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[0]!=missing;
                case "getMinY"->-64;
                case "getMaxY"->319;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4);
                    reads++;
                    yield (p.equals(stone)?Blocks.STONE:Blocks.WATER).defaultBlockState();
                }
                default->throw new AssertionError(m);
            });

    @Test void crossesFromEitherSideInBodySpace() {
        for(int yaw=0;yaw<360;yaw+=90)for(int side:new int[]{-1,1}) {
            var forward=Vec3.directionFromRotation(0,yaw);
            var at=hole.add(forward.z*.8*side,.38,-forward.x*.8*side);
            assertEquals(side==1?BobbitFeelers.RIGHT:BobbitFeelers.LEFT,
                    new BobbitFeelers().pass(sea,0,hole,yaw,at,forward.scale(.075)));
        }
    }

    @Test void biteZoneDistantStillAndHeadOnFishNeverTrigger() {
        for(var at:new Vec3[]{hole.add(.63,.3,0),hole.add(1.11,.3,0),hole.add(.8,1,0),hole.add(.8,-.1,0)})
            assertEquals(0,pulse.pass(sea,0,hole,0,at,across));
        for(var v:new Vec3[]{Vec3.ZERO,new Vec3(0,0,.03),new Vec3(-.08,0,0),new Vec3(0,.2,0)})
            assertEquals(0,pulse.pass(sea,0,hole,0,fish,v));
        assertEquals(0,reads);
        assertTrue(pulse.ready(0));
    }

    @Test void bothTheFishAndTheAntennaeNeedOpenLoadedWater() {
        missing=1;
        assertEquals(0,pulse.pass(sea,0,hole,0,fish,across));
        missing=-1;
        stone=BlockPos.containing(fish);
        assertEquals(0,pulse.pass(sea,0,hole,0,fish,across));
        stone=BlockPos.containing(hole);
        assertEquals(0,pulse.pass(sea,0,hole,0,fish,across));
        assertTrue(pulse.ready(0));
    }

    @Test void aRockBetweenTwoWetEndpointsBlocksThePassingCue() {
        var diagonal=hole.add(.8,.4,.65);
        stone=BlockPos.containing(hole).east();
        assertNotEquals(stone,BlockPos.containing(diagonal));
        assertEquals(0,pulse.pass(sea,0,hole,0,diagonal,across));
        stone=null;
        assertEquals(BobbitFeelers.RIGHT,pulse.pass(sea,0,hole,0,diagonal,across));
    }

    @Test void aPulseEndsEvenWithoutAnotherFishAndCannotLoop() {
        assertEquals(BobbitFeelers.RIGHT,pulse.pass(sea,0,hole,0,fish,across));
        for(int t=1;t<=BobbitFeelers.DURATION;t++) {
            assertEquals(0,pulse.update(sea,t,hole,true));
            assertEquals(t<BobbitFeelers.DURATION,pulse.active());
        }
        int after=reads;
        assertEquals(0,pulse.pass(sea,79,hole,0,fish,across));
        assertEquals(after,reads);
        assertEquals(BobbitFeelers.RIGHT,pulse.pass(sea,80,hole,0,fish,across));
    }

    @Test void lostCalmMotionObstructionAndMissedTickReleaseOnce() {
        for(int i=0;i<4;i++) {
            stone=null;
            var a=new BobbitFeelers();
            assertEquals(BobbitFeelers.RIGHT,a.pass(sea,0,hole,0,fish,across));
            if(i==2)stone=BlockPos.containing(hole);
            assertEquals(BobbitFeelers.STOP,a.update(sea,i==3?2:1,i==1?hole.add(.1,0,0):hole,i!=0));
            assertEquals(0,a.update(sea,3,hole,true));
            assertFalse(a.active());
            assertFalse(a.ready(4));
        }
    }

    @Test void losingAnAdjacentChunkInterruptsBeforeAnyBlockRead() {
        var edge=hole.add(.25,0,0);
        assertEquals(BobbitFeelers.LEFT,pulse.pass(sea,0,edge,0,edge.add(-.8,.3,0),across));
        missing=1;
        int before=reads;
        assertEquals(BobbitFeelers.STOP,pulse.update(sea,1,edge,true));
        assertEquals(before,reads);
    }
}
