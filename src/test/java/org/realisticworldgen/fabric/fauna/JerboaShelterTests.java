package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class JerboaShelterTests {
    @BeforeAll static void boot() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }
    @Test void theLastBoundSelectsTheFirstGlanceAndBothFinishFacingCover() {
        for(int side:new int[]{-1,1}) {
            int[] time=new int[3];
            assertEquals(side,Jerboa.glance(0,side));
            for(int tick=0;tick<Jerboa.LISTEN_TICKS;tick++) {
                int turn=Jerboa.glance(tick,side);
                time[1+side*turn]++;
                if(tick>=24)assertEquals(0,turn);
            }
            assertArrayEquals(new int[]{14,12,10},time);
        }
    }

    @Test void shelterMustBeLoadedOpenRoofedAndSafeToStepInto() {
        var hole=new BlockPos(16,65,-7);
        Map<BlockPos,BlockState> blocks=new HashMap<>();
        boolean[] loaded={true};
        var level=(LevelAccessor)Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(),new Class<?>[]{LevelAccessor.class},
                (proxy,method,args)->switch(method.getName()) {
                    case "hasChunkAt"->loaded[0];
                    case "getBlockState"->{
                        assertTrue(loaded[0]);
                        yield blocks.getOrDefault(args[0],Blocks.AIR.defaultBlockState());
                    }
                    default->throw new AssertionError(method.getName());
                });
        blocks.put(hole.below(),Blocks.RED_SAND.defaultBlockState());
        assertFalse(Jerboa.shelf(level,hole));
        blocks.put(hole.above(),Blocks.SANDSTONE.defaultBlockState());
        assertTrue(Jerboa.shelf(level,hole));
        loaded[0]=false;
        assertFalse(Jerboa.shelf(level,hole));
        loaded[0]=true;
        blocks.put(hole,Blocks.WATER.defaultBlockState());
        assertFalse(Jerboa.shelf(level,hole));
        blocks.remove(hole);
        for(var unsafe:new net.minecraft.world.level.block.Block[]{Blocks.MAGMA_BLOCK,Blocks.AIR,Blocks.BUBBLE_COLUMN,Blocks.LAVA}) {
            blocks.put(hole.below(),unsafe.defaultBlockState());
            assertFalse(Jerboa.shelf(level,hole));
        }
    }

    @Test void plainStoneAndAirAreNotLooseSandWhenGypsumIsAbsent() {
        var floor=new BlockPos(4,64,9);
        for(var block:new net.minecraft.world.level.block.Block[]{Blocks.SAND,Blocks.RED_SAND,Blocks.STONE,Blocks.AIR}) {
            var level=(LevelAccessor)Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(),new Class<?>[]{LevelAccessor.class},
                    (proxy,method,args)->switch(method.getName()) {
                        case "hasChunkAt"->true;
                        case "getBlockState"->block.defaultBlockState();
                        default->throw new AssertionError(method.getName());
                    });
            assertEquals(block==Blocks.SAND||block==Blocks.RED_SAND,HornedLizard.loose(level,floor));
        }
    }
}
