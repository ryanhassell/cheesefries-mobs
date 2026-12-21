package org.realisticworldgen.fabric;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class IbexSipTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final BlockPos pool=new BlockPos(-16,69,16);
    private final HashMap<BlockPos,BlockState> cells=new HashMap<>();
    private BlockPos missing;
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->{
        var p=(BlockPos)args[0];
        boolean loaded=missing==null||!p.atY(69).equals(missing);
        return switch(method.getName()) {
            case "hasChunkAt" -> loaded;
            case "getBlockState" -> {
                assertTrue(loaded);
                yield cells.getOrDefault(p,Blocks.AIR.defaultBlockState());
            }
            default -> throw new AssertionError(method.getName());
        };
    });
    private boolean reaches(double z,float yaw,boolean kid) {
        return Ibex.atPool(level,pool,new Vec3(-15.5,70,z),yaw,1,kid);
    }

    @Test void onlyAnOpenSurfaceUnderTheLoweredMuzzle() {
        for(var block:List.of(Blocks.GRASS_BLOCK,Blocks.SHORT_GRASS,Blocks.ICE,Blocks.LAVA,Blocks.CAULDRON)) {
            cells.put(pool,block.defaultBlockState());
            assertFalse(reaches(15.5,0,false));
        }
        cells.put(pool,Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,3));
        assertFalse(reaches(15.5,0,false));
        cells.put(pool,Blocks.WATER.defaultBlockState());
        assertTrue(reaches(15.5,0,false));
        assertFalse(reaches(15.5,0,true));
        assertTrue(reaches(15.8,0,true));
        assertFalse(reaches(15.5,180,false));
        assertFalse(reaches(14.9,0,false));
        assertFalse(Ibex.atPool(level,pool,new Vec3(-15.5,71,15.5),0,1,false));
        assertTrue(Ibex.atPool(level,pool,new Vec3(-16.5,70,16.5),-90,1,false));
    }

    @Test void blockedAndUnloadedBanks() {
        cells.put(pool,Blocks.WATER.defaultBlockState());
        for(var obstacle:List.of(pool.above(),pool.above(2),pool.north().above(),pool.north().above(2))) {
            cells.put(obstacle,Blocks.STONE.defaultBlockState());
            assertFalse(reaches(15.5,0,false));
            cells.remove(obstacle);
        }
        missing=pool;
        assertFalse(reaches(15.5,0,false));
        missing=pool.north();
        assertFalse(reaches(15.5,0,false));
    }
}
