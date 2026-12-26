package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MantisWarningTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final UUID diver=new UUID(7,9);
    private final Vec3 feet=new Vec3(8.5,20,15.5),eye=feet.add(0,.65,2.5);
    private final BlockPos site=BlockPos.containing(feet);
    private final Map<BlockPos,BlockState> blocks=new HashMap<>();
    private final MantisWarning warning=new MantisWarning();
    private int missing=-1,reads;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt","hasChunksAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[1]!=missing;
                case "getMinY"->-64;
                case "getMaxY"->319;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getZ()>>4);
                    reads++;
                    yield blocks.getOrDefault(p,(p.getY()<20?Blocks.SAND:Blocks.WATER).defaultBlockState());
                }
                default->throw new AssertionError(m);
            });

    private byte tick(long now) {return warning.step(sea,now,feet,diver,eye);}
    private void reef() {blocks.put(site.below(),Blocks.TUBE_CORAL_BLOCK.defaultBlockState());}

    @Test void bothMustFaceEachOtherAtWatchingDistance() {
        var aim=feet.add(0,.21,0).subtract(eye).normalize();
        assertTrue(MantisWarning.facing(feet,0,eye,aim));
        assertFalse(MantisWarning.facing(feet,180,eye,aim));
        assertFalse(MantisWarning.facing(feet,0,eye,aim.scale(-1)));
        for(var far:new Vec3[]{feet.add(0,.3,3.3),feet.add(0,.3,.7),feet.add(0,2.1,2)})
            assertFalse(MantisWarning.facing(feet,0,far,feet.subtract(far).normalize()));
    }

    @Test void singleDisplayBetweenStaggeredLooksAndCooldown() {
        reef();
        assertFalse(warning.due(6,5));
        assertTrue(warning.due(7,5));
        assertEquals(MantisWarning.START,tick(7));
        for(int i=8;i<=31;i++) {
            assertTrue(warning.due(i,5));
            assertEquals(0,tick(i));
        }
        assertNull(warning.viewer());
        int after=reads;
        for(int i=32;i<247;i++) {
            assertFalse(warning.due(i,5));
            assertEquals(0,tick(i));
        }
        assertEquals(after,reads);
        assertTrue(warning.due(247,5));
        assertEquals(MantisWarning.START,tick(247));
    }

    @Test void requiresLivingCoralByTheShrimp() {
        assertEquals(0,tick(1));
        blocks.put(site.east(),Blocks.DEAD_FIRE_CORAL_BLOCK.defaultBlockState());
        assertEquals(0,tick(2));
        blocks.put(site.east(),Blocks.FIRE_CORAL_BLOCK.defaultBlockState());
        assertEquals(MantisWarning.START,tick(3));
        blocks.clear();
        assertEquals(MantisWarning.STOP,tick(4));
        assertNull(warning.viewer());
    }

    @Test void waterOnlyBetweenBothEyes() {
        reef();
        for(var barrier:new net.minecraft.world.level.block.Block[]{Blocks.STONE,Blocks.GLASS,Blocks.AIR}) {
            blocks.put(site.south(),barrier.defaultBlockState());
            assertEquals(0,tick(1));
        }
        blocks.put(site.south(),Blocks.WATER.defaultBlockState()
                .setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL,5));
        assertEquals(0,tick(1));
        blocks.remove(site.south());
        assertEquals(MantisWarning.START,tick(2));
        blocks.put(site.south(),Blocks.STONE.defaultBlockState());
        assertEquals(MantisWarning.STOP,tick(3));
    }

    @Test void blockedClubsOrMissingFootingNeverStart() {
        blocks.put(site.east(),Blocks.HORN_CORAL_BLOCK.defaultBlockState());
        assertEquals(0,warning.step(sea,1,feet.add(.25,0,0),diver,eye));
        blocks.put(site.below(),Blocks.WATER.defaultBlockState());
        assertEquals(0,tick(2));
    }

    @Test void losingTheViewerOrSkippingTimeReleasesOnlyOnce() {
        reef();
        for(int i=0;i<3;i++) {
            var w=new MantisWarning();
            assertEquals(MantisWarning.START,w.step(sea,1,feet,diver,eye));
            UUID current=i==0?null:i==1?new UUID(8,10):diver;
            assertEquals(MantisWarning.STOP,w.step(sea,i==2?3:2,feet,current,current==null?null:eye));
            assertNull(w.viewer());
            assertEquals(0,w.step(sea,4,feet,diver,eye));
        }
    }

    @Test void unloadedBoundaryCannotStartOrSustainDisplay() {
        reef();
        missing=1;
        assertEquals(0,tick(1));
        missing=-1;
        assertEquals(MantisWarning.START,tick(2));
        missing=1;
        assertEquals(MantisWarning.STOP,tick(3));
        missing=0;
        int before=reads;
        assertEquals(0,tick(250));
        assertEquals(before,reads);
    }

    @Test void aWrappedGazeAndStraightAheadSettleBothEyesAtPositiveZero() {
        float wrapped=MantisShrimp.eyeOffset(PelagicFish.bearing(new Vec3(-.75,0,-.75)),135);
        float straight=MantisShrimp.eyeOffset(PelagicFish.bearing(new Vec3(-.75,0,.75)),45);
        for(int speed:new int[]{5,4}) {
            float eye=0;
            for(int t=0;t<6;t++)eye=net.minecraft.util.Mth.approach(eye,wrapped,speed);
            eye=net.minecraft.util.Mth.approach(eye,straight,speed);
            assertEquals(0,Float.floatToRawIntBits(eye));
        }
        assertEquals(-45F,MantisShrimp.eyeOffset(-65,0));
        assertEquals(45F,MantisShrimp.eyeOffset(65,0));
        assertEquals(-8F,MantisShrimp.eyeOffset(352,0));
    }
}
