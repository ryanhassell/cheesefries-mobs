package org.realisticworldgen.fabric;

import java.lang.reflect.Proxy;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PenguinSeaTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static BlockGetter column(int iceY,int[] reads) {
        return (BlockGetter)Proxy.newProxyInstance(BlockGetter.class.getClassLoader(),new Class<?>[]{BlockGetter.class},
                (proxy,method,args)->{
                    if(!method.getName().equals("getBlockState"))throw new AssertionError(method);
                    var at=(BlockPos)args[0];
                    assertEquals(-17,at.getX());
                    assertEquals(31,at.getZ());
                    assertEquals(68-reads[0]++,at.getY());
                    if(at.getY()<iceY)fail("probed under ice");
                    return (at.getY()==iceY?Blocks.PACKED_ICE:Blocks.AIR).defaultBlockState();
                });
    }

    @Test void missingChunkDoesNotFallBackToWorldReads() {
        int[] reads={0};
        assertNull(Penguin.seaInColumn(column(63,reads),null,new BlockPos.MutableBlockPos(-17,68,31)));
        assertEquals(0,reads[0]);
    }

    @Test void iceHidesTheSeaBelowIt() {
        int[] reads={0};
        var onIce=column(63,reads);
        assertNull(Penguin.seaInColumn(onIce,onIce,new BlockPos.MutableBlockPos(-17,68,31)));
        assertEquals(6,reads[0]);
    }

    @Test void deepDropStopsAtTheOriginalLimit() {
        int[] reads={0};
        var drop=column(45,reads);
        assertNull(Penguin.seaInColumn(drop,drop,new BlockPos.MutableBlockPos(-17,68,31)));
        assertEquals(20,reads[0]);
    }
}
