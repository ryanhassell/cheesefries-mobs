package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RockDoveFieldTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private final BlockPos patch=new BlockPos(-16,70,15);
    private BlockState feet=Blocks.AIR.defaultBlockState(),floor=Blocks.GRASS_BLOCK.defaultBlockState();
    private boolean loaded=true;
    private int reads;
    private final LevelReader world=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->{
                var at=(BlockPos)args[0];
                if(method.getName().equals("hasChunkAt"))return loaded;
                assertTrue(loaded);
                assertEquals("getBlockState",method.getName());
                reads++;
                if(at.equals(patch))return feet;
                assertEquals(patch.below(),at);
                return floor;
            });

    private boolean safe() {return RockDoveFlock.supported(world,patch,false);}

    @Test void aFloodOrAPlayerRemovingTheFieldInterruptsFeeding() {
        assertTrue(safe());
        for(var hazard:new net.minecraft.world.level.block.Block[]{
                Blocks.WATER,Blocks.LAVA,Blocks.STONE,Blocks.FIRE,Blocks.SOUL_FIRE}) {
            feet=hazard.defaultBlockState();
            assertFalse(safe());
        }
        feet=Blocks.SHORT_GRASS.defaultBlockState();
        assertTrue(safe());
        for(var hazard:new net.minecraft.world.level.block.Block[]{Blocks.AIR,Blocks.WATER,Blocks.MAGMA_BLOCK}) {
            floor=hazard.defaultBlockState();
            assertFalse(safe());
        }
        floor=Blocks.STONE_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE,SlabType.TOP);
        assertTrue(safe());
        floor=floor.setValue(BlockStateProperties.WATERLOGGED,true);
        assertFalse(safe());
        floor=Blocks.DIRT.defaultBlockState();
        assertTrue(safe());
    }

    @Test void onlyTheTwoLoadedCellsAreNeeded() {
        loaded=false;
        assertFalse(safe());
        assertEquals(0,reads);
        loaded=true;
        assertTrue(safe());
        assertEquals(2,reads);
    }
}
