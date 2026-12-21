package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BighornGrazeTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }
    private final BlockPos plant=new BlockPos(-16,64,16);
    private final HashMap<BlockPos,BlockState> cells=new HashMap<>();
    private BlockPos missing;
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->{
        var p=(BlockPos)args[0];
        boolean loaded=missing==null||!p.atY(64).equals(missing);
        return switch(method.getName()) {
            case "hasChunkAt" -> loaded;
            case "getBlockState" -> {
                assertTrue(loaded);
                yield cells.getOrDefault(p,(p.getY()<64?Blocks.RED_SAND:Blocks.AIR).defaultBlockState());
            }
            default -> throw new AssertionError(method.getName());
        };
    });
    private boolean reaches(double z,float yaw,float scale) {
        return BighornGraze.reachable(level,plant,-15.5,64,z,yaw,scale);
    }

    @Test void onlyGrassAtMuzzleHeightAndInFrontOfTheAnimal() {
        for(var grass:List.of(Blocks.SHORT_DRY_GRASS,Blocks.TALL_DRY_GRASS,Blocks.SHORT_GRASS,Blocks.TALL_GRASS)) {
            cells.put(plant,grass.defaultBlockState());
            assertTrue(reaches(15.5,0,1));
            assertFalse(reaches(15.5,0,.5F));
            assertTrue(reaches(15.9,0,.5F));
            assertFalse(reaches(15.5,180,1));
            assertFalse(reaches(15,0,1));
            assertFalse(BighornGraze.reachable(level,plant,-15.5,65,15.5,0,1));
        }
        for(var block:List.of(Blocks.AIR,Blocks.WATER,Blocks.WHEAT,Blocks.DEAD_BUSH,Blocks.SNOW)) {
            cells.put(plant,block.defaultBlockState());
            assertFalse(reaches(15.5,0,1));
        }
    }

    @Test void noGrazingThroughWallsOverGapsOrAcrossUnloadedChunks() {
        cells.put(plant,Blocks.SHORT_DRY_GRASS.defaultBlockState());
        for(var gap:List.of(Blocks.AIR,Blocks.MAGMA_BLOCK,Blocks.WATER)) {
            cells.put(plant.below(),gap.defaultBlockState());
            assertFalse(reaches(15.5,0,1));
        }
        cells.remove(plant.below());
        for(var p:List.of(plant.above(),plant.north(),plant.north().above())) {
            cells.put(p,Blocks.STONE.defaultBlockState());
            assertFalse(reaches(15.5,0,1));
            cells.remove(p);
        }
        missing=plant;
        assertFalse(reaches(15.5,0,1));
        missing=plant.north();
        assertFalse(reaches(15.5,0,1));
    }
}
