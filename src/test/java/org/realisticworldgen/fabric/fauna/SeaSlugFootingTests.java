package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SeaSlugFootingTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static boolean footing(BlockState cell,BlockState bed) {
        var at=new BlockPos(-5640,57,448);
        var blocks=(BlockGetter)Proxy.newProxyInstance(BlockGetter.class.getClassLoader(),
                new Class<?>[]{BlockGetter.class},(proxy,method,args)->{
            if(!method.getName().equals("getBlockState"))throw new AssertionError(method);
            if(at.equals(args[0]))return cell;
            if(at.below().equals(args[0]))return bed;
            throw new AssertionError("Outside the footprint: "+args[0]);
        });
        return SeaSlug.foothold(blocks,at);
    }

    @Test void climbableStemsAreSupportsButCannotShareTheFootCell() {
        for(var stem:new BlockState[]{Blocks.KELP.defaultBlockState(),Blocks.KELP_PLANT.defaultBlockState()}) {
            assertFalse(footing(stem,Blocks.TUBE_CORAL_BLOCK.defaultBlockState()));
            assertTrue(footing(Blocks.WATER.defaultBlockState(),stem));
        }
    }

    @Test void reefWaterAndSoftGrassRemainUsable() {
        for(var cell:new BlockState[]{Blocks.WATER.defaultBlockState(),Blocks.SEAGRASS.defaultBlockState()}) {
            assertTrue(footing(cell,Blocks.TUBE_CORAL_BLOCK.defaultBlockState()));
            assertTrue(footing(cell,Blocks.SAND.defaultBlockState()));
        }
    }

    @Test void waterNeedsSupportAndClearance() {
        var water=Blocks.WATER.defaultBlockState();
        assertFalse(footing(water,Blocks.AIR.defaultBlockState()));
        assertFalse(footing(water,water));
        assertFalse(footing(water,Blocks.SEAGRASS.defaultBlockState()));
        var slab=Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.WATERLOGGED,true);
        assertFalse(footing(slab,Blocks.SAND.defaultBlockState()));
    }
}
