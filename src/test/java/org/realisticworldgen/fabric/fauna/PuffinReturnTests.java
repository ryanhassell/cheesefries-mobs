package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PuffinReturnTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final BlockPos ledge=new BlockPos(16,70,8);
    private final Map<BlockPos,BlockState> cells=new HashMap<>();
    private boolean loaded=true;
    private int reads;
    private final LevelAccessor level=(LevelAccessor)Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(),
            new Class<?>[]{LevelAccessor.class},(proxy,method,args)->{
                var p=(BlockPos)args[0];
                assertEquals(ledge.getX(),p.getX());
                assertEquals(ledge.getZ(),p.getZ());
                if(method.getName().equals("hasChunkAt"))return loaded;
                assertTrue(loaded);
                reads++;
                var state=cells.getOrDefault(p,Blocks.AIR.defaultBlockState());
                return switch(method.getName()) {
                    case "getBlockState"->state;
                    case "getFluidState"->state.getFluidState();
                    default->throw new AssertionError(method);
                };
            });

    @Test void aClippedHeadCanSlipBelowALowLip() {
        var stone=Blocks.STONE.defaultBlockState();
        cells.put(ledge.below(),stone);
        cells.put(ledge.above(2),stone);
        // At contact the 0.44-wide bird is 0.72 blocks from the ledge centre.
        assertTrue(Puffin.descend(level,ledge,.72*.72,true));
        cells.remove(ledge.above(2));
        cells.put(ledge.above(3),stone);
        assertFalse(Puffin.descend(level,ledge,.72*.72,true));
    }

    @Test void ordinaryFlightKeepsItsThresholdWithoutTerrainReads() {
        assertTrue(Puffin.descend(level,ledge,.419,false));
        assertFalse(Puffin.descend(level,ledge,.42,false));
        assertFalse(Puffin.descend(level,ledge,.72*.72,false));
        assertFalse(Puffin.descend(level,ledge,1,true));
        assertEquals(0,reads);
    }

    @Test void aFailedApproachDoesNotDiveIntoABlockedOrUnloadedEntrance() {
        var stone=Blocks.STONE.defaultBlockState();
        cells.put(ledge.above(2),stone);
        assertFalse(Puffin.descend(level,ledge,.52,true));
        cells.put(ledge.below(),stone);
        cells.put(ledge,stone);
        assertFalse(Puffin.descend(level,ledge,.52,true));
        cells.remove(ledge);
        cells.put(ledge.above(),Blocks.WATER.defaultBlockState());
        assertFalse(Puffin.descend(level,ledge,.52,true));
        cells.remove(ledge.above());
        loaded=false;
        reads=0;
        assertFalse(Puffin.descend(level,ledge,.52,true));
        assertEquals(0,reads);
        loaded=true;
        assertTrue(Puffin.descend(level,ledge,.52,true));
    }
}
