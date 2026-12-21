package org.realisticworldgen.fabric.fauna;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.*;

class BurrowingOwlLookoutTests {
    private static final BlockPos DEN=new BlockPos(15,64,0);

    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void onlyACompletedHideStartsALookout() {
        for(var act:PerchBird.Act.values()) {
            assertFalse(BurrowingOwl.emergeWithBob(false,true,act),"collapsed or interrupted");
            assertFalse(BurrowingOwl.emergeWithBob(true,false,act),"sitter");
            assertEquals(act==PerchBird.Act.NONE||act==PerchBird.Act.BOB,
                    BurrowingOwl.emergeWithBob(true,true,act),"preserve another activity");
        }
    }

    @Test void noSearchForAReplacementWhenTheMouthIsGone() {
        boolean[] loaded={false};
        int[] reads={0};
        var reader=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
                new Class<?>[]{LevelReader.class},(proxy,method,args)->{
                    assertEquals(DEN,args[0]);
                    return switch(method.getName()) {
                        case "hasChunkAt"->loaded[0];
                        case "getBlockState"->{
                            assertTrue(loaded[0],"unloaded entrance");
                            reads[0]++;
                            yield Blocks.DIRT.defaultBlockState();
                        }
                        default->throw new AssertionError(method);
                    };
                });
        assertFalse(BurrowingOwl.atEntrance(reader,DEN,DEN.above()));
        loaded[0]=true;
        assertFalse(BurrowingOwl.atEntrance(reader,DEN,DEN.above().east()));
        assertEquals(0,reads[0]);
        assertFalse(BurrowingOwl.atEntrance(reader,DEN,DEN.above()));
        assertEquals(1,reads[0]);
    }
}
