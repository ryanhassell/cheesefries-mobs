package org.realisticworldgen.fabric.fauna;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class DwarfChameleonBloomTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private final BlockPos here=new BlockPos(15,64,8);
    private final Vec3 mouth=Vec3.atCenterOf(here);
    private final Map<BlockPos,BlockState> blocks=new HashMap<>();
    private int reads;
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->{
                var pos=(BlockPos)args[0];
                return switch(method.getName()) {
                    case "hasChunkAt"->pos.getX()<16;
                    case "getBlockState"->{
                        assertTrue(pos.getX()<16,"read unloaded chunk");
                        reads++;
                        yield blocks.getOrDefault(pos,Blocks.AIR.defaultBlockState());
                    }
                    default->throw new AssertionError(method);
                };
            });

    @Test void vanillaFlowersLeavePerchScoringAloneAndRespectChunkBoundaries() {
        blocks.put(here.east(),Blocks.DANDELION.defaultBlockState());
        blocks.put(here.north(),Blocks.POPPY.defaultBlockState());
        blocks.put(here.south(),Blocks.OXEYE_DAISY.defaultBlockState());
        assertNull(DwarfChameleon.flowerHeadNear(level,mouth.x,mouth.y,mouth.z,1.5));
        assertTrue(reads<=19);
        reads=0;
        var bloom=DwarfChameleon.Bloom.nearest(level,mouth.add(0,0,-.25));
        assertEquals(here.north(),bloom.cell());
        assertTrue(reads<=3);
        assertTrue(bloom.reachable(level,mouth));
        blocks.put(here.north(),Blocks.CORNFLOWER.defaultBlockState());
        assertFalse(bloom.reachable(level,mouth));
    }

    @Test void noPottedHazardousDiagonalOrOutOfReachTargets() {
        blocks.put(here.north(),Blocks.WITHER_ROSE.defaultBlockState());
        blocks.put(here.west(),Blocks.POTTED_POPPY.defaultBlockState());
        blocks.put(here.north().west(),Blocks.POPPY.defaultBlockState());
        blocks.put(here.above(),Blocks.CORNFLOWER.defaultBlockState());
        assertNull(DwarfChameleon.Bloom.nearest(level,mouth));
        blocks.put(here.west(),Blocks.CORNFLOWER.defaultBlockState());
        var bloom=DwarfChameleon.Bloom.nearest(level,mouth);
        assertNotNull(bloom);
        assertFalse(bloom.reachable(level,mouth.add(.49,.49,.49)));
        assertFalse(bloom.reachable(level,mouth.add(0,0,1)));
    }
}
