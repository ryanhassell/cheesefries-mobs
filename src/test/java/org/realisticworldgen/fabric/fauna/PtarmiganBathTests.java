package org.realisticworldgen.fabric.fauna;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PtarmiganBathTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void onlySettledSnowAtTheFeetOrImmediatelyBelow() {
        var at=new BlockPos(15,64,0);
        Map<BlockPos,BlockState> blocks=new HashMap<>();
        var level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
                new Class<?>[]{LevelReader.class},(proxy,method,args)->{
                    var pos=(BlockPos)args[0];
                    if(method.getName().equals("hasChunkAt")) return pos.getX()<16;
                    assertEquals("getBlockState",method.getName());
                    assertTrue(pos.equals(at)||pos.equals(at.below()),"read outside loaded footprint");
                    return blocks.getOrDefault(pos,Blocks.AIR.defaultBlockState());
                });
        assertFalse(Ptarmigan.bathSurface(level,at.east()));
        blocks.put(at.below(),Blocks.STONE.defaultBlockState());
        assertFalse(Ptarmigan.bathSurface(level,at));
        blocks.put(at,Blocks.SNOW.defaultBlockState());
        assertTrue(Ptarmigan.bathSurface(level,at));
        blocks.remove(at);
        blocks.put(at.below(),Blocks.POWDER_SNOW.defaultBlockState());
        assertFalse(Ptarmigan.bathSurface(level,at));
        blocks.put(at.below(),Blocks.SNOW_BLOCK.defaultBlockState());
        assertTrue(Ptarmigan.bathSurface(level,at));
        blocks.put(at,Blocks.WATER.defaultBlockState());
        assertFalse(Ptarmigan.bathSurface(level,at));
    }

    @Test void theTwoShakesAlternateWithAStillPause() {
        assertEquals(1F,Ptarmigan.bathRoll(16),.001F);
        assertEquals(-1F,Ptarmigan.bathRoll(40),.001F);
        for(int t=0;t<=PerchBird.Act.DUST.ticks;t++) {
            float roll=Ptarmigan.bathRoll(t);
            assertTrue(Math.abs(roll)<=1);
            if(t<=8||t>=48||t>=24&&t<=32) assertEquals(0F,roll);
        }
    }
}
