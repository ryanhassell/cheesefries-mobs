package org.realisticworldgen.fabric.fauna;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class LizardSnapTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void onlyOneSnapOnLastArrivalAndNoneOnTimeout() {
        var random=RandomSource.create(18);
        for(boolean arrived:new boolean[]{true,false}) {
            for(int i=0;i<16;i++) {
                var rhythm=new LizardMoves.Rhythm();
                rhythm.begin(random);
                int snaps=0;
                int limit=LizardMoves.SERIES_MOST*(LizardMoves.RUN_LIMIT+LizardMoves.FREEZE_MOST);
                while(rhythm.phase()!=LizardMoves.Rhythm.Phase.IDLE&&limit-->0) {
                    if(Lizard.snapDue(rhythm,arrived)) {
                        assertEquals(1,rhythm.burstsLeft());
                        assertEquals(LizardMoves.Rhythm.Phase.RUN,rhythm.phase());
                        snaps++;
                    }
                    rhythm.tick(arrived,random);
                }
                assertEquals(LizardMoves.Rhythm.Phase.IDLE,rhythm.phase());
                assertEquals(arrived?1:0,snaps);
                assertFalse(Lizard.snapDue(rhythm,true));
            }
        }
    }

    @Test void onlyLooseGroundInReachAndLoaded() {
        var here=new BlockPos(15,64,8);
        var sand=Blocks.RED_SAND.defaultBlockState();
        Map<BlockPos,BlockState> cells=Map.of(here.below(),sand,here,Blocks.SHORT_DRY_GRASS.defaultBlockState(),
                here.north().below(),sand,here.north(),Blocks.WATER.defaultBlockState(),
                here.west().below(),Blocks.OAK_PLANKS.defaultBlockState());
        var level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
                new Class<?>[]{LevelReader.class},(proxy,method,args)->{
                    var pos=(BlockPos)args[0];
                    if(method.getName().equals("hasChunkAt")) return pos.getX()<16;
                    assertEquals("getBlockState",method.getName());
                    assertTrue(pos.getX()<16,"unloaded snout");
                    return cells.getOrDefault(pos,Blocks.AIR.defaultBlockState());
                });
        assertSame(sand,Lizard.snapGround(level,here));
        assertNull(Lizard.snapGround(level,here.east()));
        assertNull(Lizard.snapGround(level,here.north()));
        assertNull(Lizard.snapGround(level,here.west()));
        assertNull(Lizard.snapGround(level,here.south()));
    }
}
