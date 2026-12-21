package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FlounderDescentTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final FlounderDescent descent=new FlounderDescent();
    private final BlockPos floor=new BlockPos(15,5,6);
    private final Vec3 high=Vec3.atCenterOf(floor.above(20));
    private final Map<BlockPos,Block> blocks=new HashMap<>();
    private int missing=Integer.MIN_VALUE,reads,deepReads;

    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt","hasChunksAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[0]!=missing;
                case "getMinY"->-64;
                case "getMaxY"->319;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4,"read an unloaded chunk");
                    reads++;
                    if(p.equals(floor))deepReads++;
                    var block=blocks.getOrDefault(p,p.equals(floor)?Blocks.SAND:Blocks.WATER);
                    var state=block.defaultBlockState();
                    yield block==Blocks.OAK_SLAB?state.setValue(BlockStateProperties.WATERLOGGED,true):state;
                }
                default->throw new AssertionError(m);
            });

    @Test void deepSoftBedDrawsTheFishIntoTheNormalSettlingRange() {
        for(var bed:new Block[]{Blocks.SAND,Blocks.RED_SAND,Blocks.GRAVEL,Blocks.MUD,Blocks.CLAY}) {
            blocks.put(floor,bed);
            Vec3 feet=high,v=Vec3.ZERO;
            deepReads=0;
            int ticks=0;
            while(ticks<350) {
                var next=descent.step(sea,feet,v,ticks,true);
                if(next==null)break;
                assertTrue(next.y<0&&next.y>=-.055);
                feet=feet.add(next);
                // AbstractFish.travelInWater after a movement with no target.
                v=next.scale(.9).add(0,-.005,0);
                ticks++;
            }
            assertTrue(ticks>250&&ticks<320);
            assertEquals(floor.getY()+4,(int)Math.floor(feet.y));
            assertEquals(high.x,feet.x);
            assertEquals(high.z,feet.z);
            assertTrue(deepReads<=1+ticks/20);
        }
    }

    @Test void fourAndThirtyBlockBoundariesAndNoRepeatedSearch() {
        assertNull(descent.step(sea,Vec3.atCenterOf(floor.above(4)),Vec3.ZERO,0,true));
        assertNotNull(descent.step(sea,Vec3.atCenterOf(floor.above(30)),Vec3.ZERO,20,true));
        assertNull(descent.step(sea,Vec3.atCenterOf(floor.above(31)),Vec3.ZERO,40,true));
        int before=reads;
        for(int i=41;i<60;i++)assertNull(descent.step(sea,high,Vec3.ZERO,i,true));
        assertEquals(before,reads);
        assertNotNull(descent.step(sea,high,Vec3.ZERO,60,true));
    }

    @Test void rockWaterloggedObstaclesAndBrokenColumnsAreNotLandingSites() {
        for(var barrier:new Block[]{Blocks.STONE,Blocks.AIR,Blocks.LAVA,Blocks.OAK_SLAB,Blocks.BUBBLE_COLUMN}) {
            blocks.put(floor.above(7),barrier);
            assertNull(descent.step(sea,high,Vec3.ZERO,0,true));
        }
        blocks.clear();
        blocks.put(floor,Blocks.STONE);
        assertNull(descent.step(sea,high,Vec3.ZERO,0,true));
    }

    @Test void aBlockedTailOrMissingChunkStopsBeforeTheNextStroke() {
        assertNotNull(descent.step(sea,high,Vec3.ZERO,0,true));
        blocks.put(BlockPos.containing(high).east(),Blocks.OAK_SLAB);
        assertNull(descent.step(sea,high,Vec3.ZERO,1,true));
        blocks.clear();
        assertNotNull(descent.step(sea,high,Vec3.ZERO,20,true));
        missing=1;
        int before=reads;
        assertNull(descent.step(sea,high,Vec3.ZERO,21,true));
        missing=0;
        assertNull(descent.step(sea,high,Vec3.ZERO,40,true));
        assertEquals(before,reads);
    }

    @Test void replacingTheBedCancelsTheNextScheduledDescent() {
        assertNotNull(descent.step(sea,high,Vec3.ZERO,0,true));
        blocks.put(floor,Blocks.STONE);
        assertNull(descent.step(sea,high,Vec3.ZERO,20,true));
        blocks.put(floor,Blocks.SAND);
        assertNull(descent.step(sea,high,Vec3.ZERO,21,true));
        assertNotNull(descent.step(sea,high,Vec3.ZERO,40,true));
    }

    @Test void interruptedAndDisplacedFishCannotReuseAStaleBed() {
        assertNotNull(descent.step(sea,high,Vec3.ZERO,0,true));
        assertNull(descent.step(sea,high,Vec3.ZERO,1,false));
        assertNull(descent.step(sea,high,Vec3.ZERO,2,true));
        assertNotNull(descent.step(sea,high,Vec3.ZERO,20,true));
        assertNull(descent.step(sea,high.add(-1,0,0),Vec3.ZERO,21,true));
        assertNull(descent.step(sea,high,new Vec3(Flounder.FLEE_SPEED,0,0),40,true));
        assertNull(descent.step(sea,high,new Vec3(0,.2,0),60,true));
        assertNotNull(descent.step(sea,high,Vec3.ZERO,80,true));
        descent.cancel();
        assertNull(descent.step(sea,high,Vec3.ZERO,81,true));
    }
}
