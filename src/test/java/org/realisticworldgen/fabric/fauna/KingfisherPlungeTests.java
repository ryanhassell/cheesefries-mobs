package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagLoader;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class KingfisherPlungeTests {
    private static final BlockPos FISH=new BlockPos(16,70,8);

    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static int depth(boolean loaded,BlockState... column) {
        var level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
                new Class<?>[]{LevelReader.class},(proxy,method,args)->{
                    var p=(BlockPos)args[0];
                    if(method.getName().equals("hasChunkAt")) {
                        assertEquals(FISH,p);
                        return loaded;
                    }
                    assertTrue(loaded,"read across unloaded bank");
                    assertEquals("getBlockState",method.getName());
                    int up=p.getY()-FISH.getY();
                    assertEquals(FISH.above(up),p);
                    assertTrue(up>=0&&up<=2);
                    return column[up];
                });
        return Kingfisher.plungeDepth(level,FISH);
    }

    @Test void unavailableFishColumnIsNeverRead() {
        assertEquals(0,depth(false));
    }

    @Test void solidCoverBreaksThePlungeEvenWhenWaterlogged() {
        // The standalone bootstrap has no datapack fluid tags.
        var registry=BuiltInRegistries.FLUID;
        var previous=registry.getTags().collect(Collectors.toMap(t->t.key(),t->t.stream().toList()));
        List<Holder<Fluid>> holders=List.of(registry.wrapAsHolder(Fluids.WATER));
        try {
            registry.prepareTagReload(new TagLoader.LoadResult<>(Registries.FLUID,Map.of(FluidTags.WATER,holders))).apply();
            var water=Blocks.WATER.defaultBlockState();
            var air=Blocks.AIR.defaultBlockState();
            var roots=Blocks.MANGROVE_ROOTS.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true);
            assertTrue(roots.getFluidState().is(FluidTags.WATER));
            assertEquals(1,depth(true,water,air));
            assertEquals(2,depth(true,Blocks.SEAGRASS.defaultBlockState(),water,air));
            assertEquals(0,depth(true,water,roots,air));
            assertEquals(0,depth(true,water,Blocks.STONE.defaultBlockState()));
            assertEquals(0,depth(true,water,water,Blocks.ICE.defaultBlockState()));
            assertEquals(0,depth(true,water,water,water));
            assertEquals(0,depth(true,air));
        } finally {
            registry.prepareTagReload(new TagLoader.LoadResult<>(Registries.FLUID,previous)).apply();
        }
    }
}
