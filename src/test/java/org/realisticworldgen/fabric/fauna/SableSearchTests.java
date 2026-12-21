package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SableSearchTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private int reads,checks;
    private boolean allReady;
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->{
                if(method.getName().equals("hasChunk")) {
                    checks++;
                    return allReady||(int)args[0]<0;
                }
                if(method.getName().equals("getBlockState")) {
                    assertTrue(allReady||((BlockPos)args[0]).getX()<0,"read beyond loaded columns");
                    reads++;
                    return Blocks.AIR.defaultBlockState();
                }
                throw new AssertionError(method);
            });

    private static final BlockPos EDGE=new BlockPos(-1,65,8);

    @Test void denSkipsMissingColumnsWithoutDiscardingTheLoadedPart() {
        assertNull(SableGoals.findDen(level,EDGE,SableGoals.Den.RADIUS,SableGoals.Den.BAND));
        assertEquals(15*29*7,reads);
        assertEquals(6,checks);
    }

    @Test void alarmTreeSkipsMissingColumns() {
        assertNull(SableGoals.trunkNear(level,EDGE,SableGoals.Tree.RANGE,SableGoals.Tree.BAND));
        assertEquals(13*25*7,reads);
        assertEquals(6,checks);
    }

    @Test void anotherSearchSeesNewlyAvailableChunks() {
        assertNull(SableGoals.findDen(level,EDGE,1,0));
        assertEquals(6,reads);
        allReady=true;
        reads=0;
        assertNull(SableGoals.findDen(level,EDGE,1,0));
        assertEquals(9,reads);
    }

    @Test void loadedEmptyTerrainStillVisitsTheEntireBand() {
        allReady=true;
        assertNull(SableGoals.trunkNear(level,EDGE,12,3));
        assertEquals(25*25*7,reads);
        assertEquals(6,checks);
    }
}
