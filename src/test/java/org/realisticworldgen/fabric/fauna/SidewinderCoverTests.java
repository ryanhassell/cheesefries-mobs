package org.realisticworldgen.fabric.fauna;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SidewinderCoverTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private final BlockPos site=new BlockPos(15,64,-3);
    private final Map<BlockPos,BlockState> blocks=new HashMap<>();
    private boolean eastLoaded=true;
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->{
                var p=(BlockPos)args[0];
                boolean loaded=eastLoaded||p.getX()<16;
                if(method.getName().equals("hasChunkAt")) return loaded;
                assertTrue(loaded,"unloaded terrain read");
                assertTrue(site.distManhattan(p)<=1,"outside the hiding place");
                var state=blocks.getOrDefault(p,Blocks.AIR.defaultBlockState());
                return switch(method.getName()) {
                    case "getBlockState"->state;
                    case "getFluidState"->state.getFluidState();
                    default->throw new AssertionError(method);
                };
            });

    @Test void onlyLossOfTheLastShelterExposesTheSnake() {
        blocks.put(site.below(),Blocks.RED_SAND.defaultBlockState());
        blocks.put(site.east(),Blocks.DEAD_BUSH.defaultBlockState());
        blocks.put(site.south(),Blocks.SAND.defaultBlockState());
        assertTrue(Sidewinder.burySite(level,site));
        blocks.remove(site.south());
        assertTrue(Sidewinder.burySite(level,site));
        blocks.remove(site.east());
        assertEquals(Sidewinder.Cover.EXPOSED,Sidewinder.cover(level,site,true,true));
        assertFalse(Sidewinder.burySite(level,site));
        eastLoaded=false;
        assertEquals(Sidewinder.Cover.UNKNOWN,Sidewinder.cover(level,site,true,true));
        assertFalse(Sidewinder.burySite(level,site.east()));
        blocks.put(site.west(),Blocks.RED_SAND.defaultBlockState());
        assertTrue(Sidewinder.burySite(level,site));
    }

    @Test void evenABushInTheCellNeedsDrySandAndClearance() {
        blocks.put(site,Blocks.DEAD_BUSH.defaultBlockState());
        blocks.put(site.below(),Blocks.SAND.defaultBlockState());
        assertTrue(Sidewinder.burySite(level,site));
        blocks.put(site.above(),Blocks.STONE.defaultBlockState());
        assertFalse(Sidewinder.burySite(level,site));
        blocks.remove(site.above());
        blocks.put(site.below(),Blocks.OAK_PLANKS.defaultBlockState());
        assertFalse(Sidewinder.burySite(level,site));
        blocks.put(site.below(),Blocks.SAND.defaultBlockState());
        blocks.put(site.east(),Blocks.DEAD_BUSH.defaultBlockState());
        blocks.put(site,Blocks.WATER.defaultBlockState());
        assertFalse(Sidewinder.burySite(level,site));
    }
}
