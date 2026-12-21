package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HareBarkTests {
    @BeforeAll static void init() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }
    private final BlockPos at=new BlockPos(15,70,0);
    private final HashMap<BlockPos,BlockState> map=new HashMap<>();
    private boolean loaded=true;
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->switch(method.getName()) {
                case "hasChunkAt" -> loaded;
                case "getBlockState" -> {
                    assertTrue(loaded);
                    yield map.getOrDefault((BlockPos)args[0],Blocks.AIR.defaultBlockState());
                }
                default -> throw new AssertionError(method);
            });
    private void stand(Direction direction,BlockState bark) {
        var trunk=at.relative(direction);
        map.clear();
        map.put(trunk,bark);
        map.put(trunk.above(),bark);
        map.put(trunk.below(),Blocks.PODZOL.defaultBlockState());
        map.put(at.below(),Blocks.GRASS_BLOCK.defaultBlockState());
        map.put(at,Blocks.SNOW.defaultBlockState());
    }
    @Test void exposedWinterFoodIsNeverAStandableGrazePatch() {
        for(var dir:Direction.Plane.HORIZONTAL) for(var tree:List.of(Blocks.SPRUCE_LOG,Blocks.BIRCH_LOG)) {
            var bark=tree.defaultBlockState();
            stand(dir,bark);
            assertTrue(SnowshoeHare.barkFace(level,at,dir));
            assertFalse(SnowshoeHare.standingFood(bark));
            assertEquals(0,SnowshoeHare.worth(true,false,bark));
            map.remove(at);
            assertTrue(SnowshoeHare.barkFace(level,at,dir));
            map.remove(at.relative(dir).above());
            assertFalse(SnowshoeHare.barkFace(level,at,dir));
        }
    }
    @Test void logsNeedRootsAndAnUnobstructedDrySide() {
        var dir=Direction.EAST;
        var log=Blocks.SPRUCE_LOG.defaultBlockState();
        for(var block:List.of(Blocks.STRIPPED_SPRUCE_LOG,Blocks.BIRCH_PLANKS,Blocks.OAK_LOG)) {
            stand(dir,block.defaultBlockState());
            assertFalse(SnowshoeHare.barkFace(level,at,dir));
        }
        stand(dir,log.setValue(RotatedPillarBlock.AXIS,Direction.Axis.X));
        assertFalse(SnowshoeHare.barkFace(level,at,dir));
        for(var pos:List.of(at,at.below(),at.above(),at.east().below(),at.east().above())) {
            stand(dir,log);
            map.put(pos,Blocks.WATER.defaultBlockState());
            assertFalse(SnowshoeHare.barkFace(level,at,dir));
        }
        stand(dir,log);
        loaded=false;
        assertFalse(SnowshoeHare.barkFace(level,at,dir));
    }
}
