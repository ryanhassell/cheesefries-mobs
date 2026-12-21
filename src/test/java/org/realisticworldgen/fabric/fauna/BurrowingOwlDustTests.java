package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BurrowingOwlDustTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final BlockPos FEET=new BlockPos(15,71,-16);
    private static LevelReader site(boolean loaded,Block here,Block below) {
        return (LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),new Class<?>[]{LevelReader.class},
                (proxy,method,args)->switch(method.getName()) {
                    case "hasChunkAt" -> {assertEquals(FEET,args[0]);yield loaded;}
                    case "getBlockState" -> {
                        assertTrue(loaded,"unloaded patch");
                        if(FEET.equals(args[0])) yield here.defaultBlockState();
                        assertEquals(FEET.below(),args[0]);
                        yield below.defaultBlockState();
                    }
                    default -> throw new AssertionError(method);
                });
    }

    @Test void useOnlyLooseSoilBeneathTheOwl() {
        for(var ground:new Block[]{Blocks.SAND,Blocks.RED_SAND,Blocks.DIRT,Blocks.COARSE_DIRT})
            assertTrue(BurrowingOwl.looseSoil(site(true,Blocks.AIR,ground),FEET));
        for(var perch:new Block[]{Blocks.OAK_FENCE,Blocks.OAK_LOG,Blocks.STONE,Blocks.GRASS_BLOCK,Blocks.MUD,Blocks.AIR})
            assertFalse(BurrowingOwl.looseSoil(site(true,Blocks.AIR,perch),FEET));
    }

    @Test void noBathInWaterSnowOrAnUnloadedCell() {
        for(var cover:new Block[]{Blocks.WATER,Blocks.SNOW,Blocks.POWDER_SNOW,Blocks.CACTUS})
            assertFalse(BurrowingOwl.looseSoil(site(true,cover,Blocks.DIRT),FEET));
        assertFalse(BurrowingOwl.looseSoil(site(false,Blocks.AIR,Blocks.SAND),FEET));
    }
}
