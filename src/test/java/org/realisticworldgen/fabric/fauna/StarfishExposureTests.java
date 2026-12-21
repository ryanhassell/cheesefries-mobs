package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.StarfishExposure.*;

class StarfishExposureTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final class Pool {
        final BlockPos cell=new BlockPos(-1,62,16);
        boolean loaded=true;
        BlockState water=Blocks.WATER.defaultBlockState();
        BlockState bed=Blocks.STONE.defaultBlockState();
        int reads;
        final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
                new Class<?>[]{LevelReader.class},(proxy,method,args)->{
                    if(method.getName().equals("hasChunkAt")) {
                        assertEquals(cell,args[0]);
                        return loaded;
                    }
                    assertTrue(loaded,"read an unloaded cell");
                    if(method.getName().equals("getBlockState")&&cell.below().equals(args[0])) return bed;
                    assertEquals(cell,args[0]);
                    reads++;
                    return switch(method.getName()) {
                        case "getFluidState" -> water.getFluidState();
                        case "getBlockState" -> water;
                        default -> throw new AssertionError(method.getName());
                    };
                });

        StarfishExposure check(StarfishExposure prior,boolean wall) {
            return prior.sample(level,cell,wall,p->level.getFluidState(p).is(Fluids.WATER));
        }
    }

    @Test void twoIntervalsInAirThenGoneEvenIfWatched() {
        assertEquals(40,FlatSprite.CHECK_EVERY);
        for(boolean wall:new boolean[]{true,false}) {
            Pool pool=new Pool();
            var state=pool.check(UNSEEN,wall);
            assertEquals(WET,state);
            pool.water=Blocks.AIR.defaultBlockState();
            for(var expected:new StarfishExposure[]{CURLED,DRYING,LOST}) {
                state=pool.check(state,wall);
                assertEquals(expected,state);
                assertEquals(expected!=LOST,state.curled());
                assertEquals(expected!=LOST,Starfish.stays(state!=LOST,true,Starfish.MAX_AGE,true));
            }
        }
    }

    @Test void aRefillReleasesTheArmAndResetsTheAllowance() {
        Pool pool=new Pool();
        for(var previous:new StarfishExposure[]{CURLED,DRYING}) {
            var wet=pool.check(previous,true);
            assertEquals(WET,wet);
            assertFalse(wet.curled());
            pool.water=Blocks.AIR.defaultBlockState();
            assertEquals(CURLED,pool.check(wet,true));
            pool.water=Blocks.WATER.defaultBlockState();
        }
    }

    @Test void noDryPlacementOrResurrection() {
        Pool pool=new Pool();
        pool.water=Blocks.AIR.defaultBlockState();
        assertEquals(LOST,pool.check(UNSEEN,false));
        pool.water=Blocks.WATER.defaultBlockState();
        assertEquals(LOST,pool.check(LOST,true));
    }

    @Test void lavaIceAndSolidFillNeverCountAsAir() {
        Pool pool=new Pool();
        for(var block:new net.minecraft.world.level.block.Block[]{Blocks.LAVA,Blocks.ICE,Blocks.STONE}) {
            pool.water=block.defaultBlockState();
            for(var previous:new StarfishExposure[]{WET,CURLED,DRYING})
                assertEquals(LOST,pool.check(previous,false));
        }
    }

    @Test void anUnloadedPoolNeitherDriesNorRefreshesAWallSprite() {
        Pool pool=new Pool();
        pool.loaded=false;
        for(var prior:values()) assertEquals(prior,pool.check(prior,true));
        assertEquals(0,pool.reads);
        pool.loaded=true;
        pool.water=Blocks.AIR.defaultBlockState();
        assertEquals(LOST,pool.check(DRYING,true));
    }

    @Test void steadyWaterNeedsOnlyTheOriginalFluidRead() {
        Pool pool=new Pool();
        var state=UNSEEN;
        for(int i=0;i<100;i++) state=pool.check(state,false);
        assertEquals(WET,state);
        assertEquals(100,pool.reads);
    }

    @Test void losingTheBedOrAgingOutStillWins() {
        Pool pool=new Pool();
        pool.water=Blocks.AIR.defaultBlockState();
        var state=pool.check(WET,false);
        assertTrue(state.curled());
        assertTrue(Starfish.stays(state!=LOST,Starfish.bedHolds(pool.level,pool.cell),40,false));
        pool.bed=Blocks.AIR.defaultBlockState();
        assertFalse(Starfish.stays(state!=LOST,Starfish.bedHolds(pool.level,pool.cell),40,true));
        assertFalse(Starfish.stays(state!=LOST,true,Starfish.MAX_AGE,false));
    }
}
