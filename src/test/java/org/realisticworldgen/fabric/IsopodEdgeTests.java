package org.realisticworldgen.fabric;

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

class IsopodEdgeTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final IsopodEdge edge=new IsopodEdge();
    private final Map<BlockPos,Block> cells=new HashMap<>();
    private final BlockPos lip=new BlockPos(16,9,4);
    private Vec3 feet=new Vec3(15.8,10,4.25);
    private float yaw;
    private int missing=Integer.MIN_VALUE,reads,tick;

    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt","hasChunksAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->(int)args[0]!=missing;
                case "getMinY"->-64;
                case "getMaxY"->319;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4,"unloaded read");
                    reads++;
                    var block=cells.getOrDefault(p,p.getY()<10?Blocks.GRAVEL:Blocks.WATER);
                    var state=block.defaultBlockState();
                    yield block==Blocks.OAK_SLAB?state.setValue(BlockStateProperties.WATERLOGGED,true):state;
                }
                default->throw new AssertionError(m);
            });

    private void advance(int n,boolean free) {
        for(int i=0;i<n;i++)edge.tick(sea,feet,yaw,tick++,free);
    }

    @Test void oneSidedDropFollowsTheBodyAndInterpolates() {
        cells.put(lip,Blocks.WATER);
        advance(1,true);
        assertEquals(0,edge.pose(true,0));
        assertEquals(.0625F,edge.pose(true,.5F));
        advance(7,true);
        assertEquals(1,edge.pose(true,1));
        assertEquals(0,edge.pose(false,1));
        assertTrue(reads<=24);
        // Face east instead of south. The same hole is now on the other side.
        yaw=-90;
        advance(13,true);
        assertEquals(0,edge.pose(true,1));
        advance(79,true);
        assertEquals(0,edge.pose(false,1));
        advance(8,true);
        assertEquals(0,edge.pose(true,1));
        assertEquals(1,edge.pose(false,1));
    }

    @Test void wideStepStaggersBothFeelersAndRestsBetweenProbes() {
        feet=new Vec3(15.5,10,4.55);
        cells.put(new BlockPos(15,9,5),Blocks.WATER);
        advance(3,true);
        assertEquals(.375F,edge.pose(true,1));
        assertEquals(0,edge.pose(false,1));
        advance(8,true);
        assertEquals(1,edge.pose(true,1));
        assertEquals(1,edge.pose(false,1));
        advance(17,true);
        assertEquals(0,edge.pose(true,1));
        assertEquals(0,edge.pose(false,1));
        int before=reads;
        advance(72,true);
        assertEquals(before,reads);
        advance(1,true);
        assertTrue(edge.pose(true,1)>0);
    }

    @Test void flatFloorVoidAndObstructedWaterDoNotTrigger() {
        advance(10,true);
        assertEquals(0,edge.pose(true,1));
        for(var block:new Block[]{Blocks.AIR,Blocks.OAK_SLAB,Blocks.LAVA}) {
            cells.put(lip,block);
            advance(5,true);
            assertEquals(0,edge.pose(true,1));
        }
        cells.put(lip,Blocks.WATER);
        for(var block:new Block[]{Blocks.STONE,Blocks.OAK_SLAB,Blocks.AIR}) {
            cells.put(lip.above(),block);
            advance(5,true);
            assertEquals(0,edge.pose(true,1));
        }
        cells.clear();
        cells.put(lip,Blocks.WATER);
        feet=feet.add(0,.25,0);
        advance(5,true);
        assertEquals(0,edge.pose(true,1));
        feet=feet.add(0,-.25,0);
        cells.put(lip.west(),Blocks.WATER);
        advance(5,true);
        assertEquals(0,edge.pose(true,1));
        cells.remove(lip.west());
        advance(5,true);
        assertTrue(edge.pose(true,1)>0);
    }

    @Test void missingChunkCannotStartOrSustainAProbe() {
        cells.put(lip,Blocks.WATER);
        missing=1;
        advance(10,true);
        assertEquals(0,edge.pose(true,1));
        missing=Integer.MIN_VALUE;
        advance(10,true);
        assertEquals(1,edge.pose(true,1));
        missing=1;
        advance(8,true);
        assertEquals(0,edge.pose(true,1));
        missing=0;
        int before=reads;
        advance(100,true);
        assertEquals(before,reads);
    }

    @Test void interruptionReleasesImmediatelyAndDoesNotPollDuringCooldown() {
        cells.put(lip,Blocks.WATER);
        advance(8,true);
        assertEquals(1,edge.pose(true,1));
        int before=reads;
        advance(1,false);
        assertEquals(0,edge.pose(true,1));
        advance(91,true);
        assertEquals(before,reads);
        advance(100,false);
        assertEquals(before,reads);
    }
}
