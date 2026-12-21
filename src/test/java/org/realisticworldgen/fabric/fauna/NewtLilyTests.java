package org.realisticworldgen.fabric.fauna;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class NewtLilyTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private final BlockPos here=new BlockPos(15,64,8);
    private final Map<BlockPos,BlockState> pond=new HashMap<>();
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->{
                var pos=(BlockPos)args[0];
                if(method.getName().equals("hasChunkAt")) return pos.getX()<16;
                assertTrue(pos.getX()<16,"unloaded pond edge");
                var state=pond.getOrDefault(pos,Blocks.AIR.defaultBlockState());
                return switch(method.getName()) {
                    case "getBlockState"->state;
                    case "getFluidState"->state.getFluidState();
                    default->throw new AssertionError(method);
                };
            });

    private void pad(BlockPos pos) {
        pond.put(pos.below(),Blocks.CLAY.defaultBlockState());
        pond.put(pos,Blocks.WATER.defaultBlockState());
        pond.put(pos.above(),Blocks.LILY_PAD.defaultBlockState());
    }

    @Test void restsUnderLocalPadThenAdjacentCoverWithoutCrossingChunkEdge() {
        pad(here.east());
        pad(here.west(2));
        pad(here.south().west());
        pond.put(here,Blocks.WATER.defaultBlockState());
        assertNull(Newt.leafBed(level,here));
        assertNull(Newt.lilyCover(level,here));
        pad(here.west());
        assertEquals(here.west(),Newt.lilyCover(level,here));
        pad(here);
        assertEquals(here,Newt.lilyCover(level,here));
    }

    @Test void needsShallowStillWaterAndIntactPad() {
        var to=here.north();
        pad(to);
        assertNull(Newt.lilyCover(level,here));
        pond.put(here,Blocks.WATER.defaultBlockState());
        assertEquals(to,Newt.lilyCover(level,here));
        pond.put(to,Blocks.WATER.defaultBlockState().setValue(BlockStateProperties.LEVEL,1));
        assertNull(Newt.lilyCover(level,here));
        pond.put(to,Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true));
        assertNull(Newt.lilyCover(level,here));
        pond.put(to,Blocks.WATER.defaultBlockState());
        pond.put(to.below(),Blocks.WATER.defaultBlockState());
        assertNull(Newt.lilyCover(level,here));
        pad(to);
        pond.remove(to.above());
        assertNull(Newt.lilyCover(level,here));
    }
}
