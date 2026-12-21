package org.realisticworldgen.fabric;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class JellyfishRestTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final JellyfishRest rest=new JellyfishRest();
    private final BlockPos water=new BlockPos(-1,10,15);
    private Vec3 feet=Vec3.atBottomCenterOf(water);
    private Block floor=Blocks.SAND,cell=Blocks.WATER;
    private int sky=13,darken=11,lamp,checks,reads,samples,tick;
    private boolean loaded=true;
    private final LevelReader sea=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt","getMaxLocalRawBrightness"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->{
                    checks++;
                    assertEquals(-1,args[0]);
                    assertEquals(0,args[1]);
                    yield loaded;
                }
                case "getBlockState"->{
                    assertTrue(loaded);
                    reads++;
                    if(args[0].equals(water.below()))yield floor.defaultBlockState();
                    assertEquals(water,args[0]);
                    var state=cell.defaultBlockState();
                    yield cell==Blocks.OAK_SLAB?state.setValue(BlockStateProperties.WATERLOGGED,true):state;
                }
                case "getSkyDarken"->darken;
                case "getRawBrightness"->{
                    assertTrue(loaded);
                    assertEquals(water,args[0]);
                    samples++;
                    yield Math.max(sky-(int)args[1],lamp);
                }
                default->throw new AssertionError(m);
            });

    private void step(int ticks,boolean settled) {
        for(int i=0;i<ticks;i++)rest.tick(sea,feet,tick++,settled);
    }

    @Test void duskQuietensTheBeatAndALampReopensTheArms() {
        darken=0;
        step(80,true);
        assertEquals(0,rest.pose(1));
        darken=11;
        step(1,true);
        assertEquals(0,rest.pose(0));
        assertEquals(1F/128,rest.pose(.5F));
        step(63,true);
        assertEquals(1,rest.pose(1));
        assertEquals(.65F,rest.rate(false),.00001F);
        lamp=5;
        step(16,true);
        assertEquals(1,rest.pose(1));
        lamp=12;
        step(32,true);
        assertEquals(0,rest.pose(1));
        assertEquals(1,rest.rate(false));
        lamp=4;
        step(60,true);
        assertEquals(0,rest.pose(1));
    }

    @Test void disturbanceWinsOnFirstTickAndFlightNeverSamplesTheBed() {
        step(70,true);
        assertEquals(1,rest.pose(1));
        step(1,false);
        assertEquals(1,rest.rate(true));
        assertEquals(.875F,rest.pose(1));
        step(49,false);
        assertEquals(0,rest.pose(1));
        assertEquals(7,checks);
        assertEquals(14,reads);
        assertEquals(7,samples);
    }

    @Test void supportedOnMudInShadeButNotFloatingOrInBlockedOrDryWater() {
        floor=Blocks.MUD;
        darken=0;
        sky=1;
        step(70,true);
        assertEquals(0,rest.pose(1));
        feet=feet.add(0,-.125,0);
        for(var block:new Block[]{Blocks.AIR,Blocks.OAK_SLAB,Blocks.LAVA}) {
            cell=block;
            step(70,true);
            assertEquals(0,rest.pose(1));
        }
        assertEquals(0,samples);
        cell=Blocks.WATER;
        step(70,true);
        assertEquals(1,rest.pose(1));
        floor=Blocks.WATER;
        step(40,true);
        assertEquals(0,rest.pose(1));
    }

    @Test void missingChunkCancelsQuietPoseWithoutLightOrBlockReads() {
        step(70,true);
        loaded=false;
        step(40,true);
        assertEquals(0,rest.pose(1));
        assertEquals(14,reads);
        assertEquals(7,samples);
    }
}
