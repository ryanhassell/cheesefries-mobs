package org.realisticworldgen.fabric;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.*;

class DuckSieveTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final BlockPos HERE=new BlockPos(15,64,15);

    private static BlockState sample(boolean loaded,BlockState plant,BlockState cover,int rise,double lift,int reads) {
        int[] count={0};
        var column=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),new Class<?>[]{LevelReader.class},
                (proxy,method,args)->switch(method.getName()) {
                    case "hasChunkAt"->loaded;
                    case "getBlockState"->{
                        assertTrue(loaded);
                        count[0]++;
                        if(HERE.equals(args[0])) yield plant;
                        if(HERE.above().equals(args[0])) yield cover;
                        throw new AssertionError("outside the surface pair");
                    }
                    default->throw new AssertionError(method);
                });
        var result=Duck.surfaceFood(column,HERE.above(rise),lift);
        assertEquals(reads,count[0]);
        if(result==null)return null;
        assertEquals(HERE.getY()+rise+lift+.12,result.height(),1e-9);
        return result.plant();
    }

    @Test void exposedTipsStayInReachDuringTheSurfaceLift() {
        var air=Blocks.AIR.defaultBlockState();
        var tall=Blocks.TALL_SEAGRASS.defaultBlockState();
        for(var plant:new BlockState[]{Blocks.SEAGRASS.defaultBlockState(),
                tall.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF,DoubleBlockHalf.UPPER)}) {
            assertSame(plant,sample(true,plant,air,0,.65,2));
            assertSame(plant,sample(true,plant,air,1,.34,2));
            assertNull(sample(true,plant,air,1,.35,1));
            assertNull(sample(false,plant,air,0,.65,0));
        }
        assertNull(sample(true,tall.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF,DoubleBlockHalf.LOWER),air,0,.65,1));
    }

    @Test void leaveBuildsDeepGrassAndOtherPlantsAlone() {
        for(var cover:new BlockState[]{Blocks.WATER.defaultBlockState(),Blocks.LILY_PAD.defaultBlockState(),
                Blocks.GLASS.defaultBlockState()})
            assertNull(sample(true,Blocks.SEAGRASS.defaultBlockState(),cover,0,.65,2));
        for(var cover:new BlockState[]{Blocks.AIR.defaultBlockState(),Blocks.LILY_PAD.defaultBlockState(),Blocks.GLASS.defaultBlockState()})
            assertNull(sample(true,Blocks.WATER.defaultBlockState(),cover,0,.65,2));
        for(var block:new net.minecraft.world.level.block.Block[]{Blocks.KELP,Blocks.SEA_PICKLE,Blocks.SHORT_GRASS})
            assertNull(sample(true,block.defaultBlockState(),Blocks.AIR.defaultBlockState(),0,.65,1));
    }
}
