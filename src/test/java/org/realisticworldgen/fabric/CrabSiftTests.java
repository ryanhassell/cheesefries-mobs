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

class CrabSiftTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final CrabSift sift=new CrabSift();
    private final BlockPos sand=new BlockPos(15,9,5);
    private final Vec3 feet=Vec3.atBottomCenterOf(sand.above());
    private final Map<BlockPos,Block> blocks=new HashMap<>();
    private int reads,checks,phase,missing=Integer.MIN_VALUE;

    private final LevelReader shore=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunksAt","hasChunkAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->{checks++;yield (int)args[0]!=missing;}
                case "getMinY"->-64;
                case "getMaxY"->319;
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4,"unloaded read");
                    reads++;
                    var block=blocks.getOrDefault(p,p.getY()<10?Blocks.SAND:Blocks.AIR);
                    var state=block.defaultBlockState();
                    yield block==Blocks.OAK_SLAB?state.setValue(BlockStateProperties.WATERLOGGED,true):state;
                }
                default->throw new AssertionError(m);
            });

    private void tick(int ticks,boolean calm) {
        for(int i=0;i<ticks;i++)sift.tick(shore,feet,0,phase++,calm);
    }

    @Test void onlyAnOpenWetSandEdgeSupportsThePick() {
        assertFalse(CrabSift.wetSand(shore,feet,0));
        for(var block:new Block[]{Blocks.LAVA,Blocks.OAK_SLAB,Blocks.ICE}) {
            blocks.put(sand.east(),block);
            assertFalse(CrabSift.wetSand(shore,feet,0));
        }
        blocks.put(sand.east(),Blocks.WATER);
        assertTrue(CrabSift.wetSand(shore,feet,0));
        blocks.put(sand,Blocks.RED_SAND);
        assertTrue(CrabSift.wetSand(shore,feet,0));
        assertFalse(CrabSift.wetSand(shore,feet.add(0,.1,0),0));
        for(var block:new Block[]{Blocks.CLAY,Blocks.GRAVEL,Blocks.STONE,Blocks.WATER}) {
            blocks.put(sand,block);
            assertFalse(CrabSift.wetSand(shore,feet,0));
        }
        blocks.put(sand,Blocks.SAND);
        blocks.put(sand.east().above(),Blocks.STONE);
        assertFalse(CrabSift.wetSand(shore,feet,0));
        blocks.put(sand.east().above(),Blocks.WATER);
        assertFalse(CrabSift.wetSand(shore,feet,0));
    }

    @Test void theCutterMustLandOnSandAtTheActualHeading() {
        var at=feet.add(-.4,0,0);
        blocks.put(sand.north(),Blocks.WATER);
        blocks.put(sand.west(),Blocks.STONE);
        assertFalse(CrabSift.wetSand(shore,at,0));
        assertTrue(CrabSift.wetSand(shore,at,180));
        blocks.put(sand.west(),Blocks.RED_SAND);
        assertFalse(CrabSift.wetSand(shore,at,0),"water is diagonal from the pinch");
        blocks.put(sand.west().north(),Blocks.WATER);
        assertTrue(CrabSift.wetSand(shore,at,0));
    }

    @Test void missingChunkSkipsTheWaterAndTheWholeSweep() {
        missing=1;
        blocks.put(sand.east(),Blocks.WATER);
        assertFalse(CrabSift.wetSand(shore,feet,0));
        blocks.put(sand.west(),Blocks.WATER);
        assertFalse(CrabSift.wetSand(shore,feet,0));
        missing=0;
        int before=reads;
        assertFalse(CrabSift.wetSand(shore,feet,0));
        assertEquals(before,reads);
    }

    @Test void onePickPerCooldownWithFractionalMotionAndNoRestingScans() {
        blocks.put(sand.east(),Blocks.WATER);
        tick(10,true);
        assertEquals(9.5F,sift.time(.5F));
        tick(26,true);
        assertEquals(36,sift.time(1));
        tick(1,true);
        assertEquals(0,sift.time(1));
        int before=checks;
        tick(143,true);
        assertEquals(before,checks);
        tick(1,true);
        assertEquals(1,sift.time(1));
    }

    @Test void dangerAndLostWaterCancelThePick() {
        blocks.put(sand.east(),Blocks.WATER);
        tick(12,true);
        assertEquals(12,sift.time(1));
        tick(1,false);
        assertEquals(0,sift.time(1));
        int before=checks;
        tick(167,true);
        assertEquals(before,checks);
        tick(8,true);
        blocks.clear();
        tick(4,true);
        assertEquals(0,sift.time(1));
        before=checks;
        tick(300,false);
        assertEquals(before,checks);
    }
}
