package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.Spots;

import static org.junit.jupiter.api.Assertions.*;

class FlamingoWadingTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final BlockPos BANK=new BlockPos(15,63,-1),WET=BANK.east();
    private final Map<BlockPos,BlockState> cells=new HashMap<>();
    private BlockState state(BlockPos p) {return cells.getOrDefault(p,Blocks.AIR.defaultBlockState());}

    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->switch(method.getName()) {
                case "hasChunkAt","hasChunk"->true;
                case "getBlockState"->state((BlockPos)args[0]);
                default->throw new AssertionError(method);
            });
    private final Spots.LevelEnv env=new Spots.LevelEnv(level);
    private final FlamingoRules.Shore shore=new FlamingoRules.Shore() {
        private final FlamingoRules.Shore live=Flamingo.shoreOf(level);
        // The unit bootstrap has no datapack tags. These fixtures all use source water.
        public boolean water(BlockPos p) {return state(p).getFluidState().getType()==Fluids.WATER;}
        public boolean solid(BlockPos p) {return live.solid(p);}
        public boolean free(BlockPos p) {return live.free(p);}
    };

    private void site(BlockState cell) {
        cells.put(BANK.below(),Blocks.SAND.defaultBlockState());
        cells.put(WET.below(),Blocks.SAND.defaultBlockState());
        cells.put(WET,cell);
        assertTrue(shore.water(WET));
    }

    private BlockPos choose() {
        return FlamingoRules.chooseWade(env,shore,new Spots.Claims(),new UUID(0,17),BANK,RandomSource.create(847),500);
    }

    @Test void waterloggedObstaclesCannotSupplyTheOnlyWadeOrFeedSite() {
        for(var block:List.of(Blocks.MANGROVE_ROOTS,Blocks.OAK_SLAB,Blocks.SEA_PICKLE)) {
            site(block.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true));
            assertFalse(shore.free(WET));
            assertFalse(FlamingoRules.wadeCell(shore,WET));
            assertFalse(FlamingoRules.shoreCell(shore,BANK));
            assertNull(choose());
            assertNull(FlamingoRules.feedCell(env,shore,WET,RandomSource.create(847)));
        }
    }

    @Test void clearWaterAndSoftWaterPlantsStillWork() {
        for(var block:List.of(Blocks.WATER,Blocks.SEAGRASS,Blocks.TUBE_CORAL)) {
            site(block.defaultBlockState());
            assertTrue(FlamingoRules.wadeCell(shore,WET));
            assertTrue(FlamingoRules.shoreCell(shore,BANK));
            assertEquals(WET,choose());
            assertEquals(WET,FlamingoRules.feedCell(env,shore,WET,RandomSource.create(847)));
        }
    }

    @Test void aBlockedColumnLeavesTheAdjacentShallowsAvailable() {
        site(Blocks.MANGROVE_ROOTS.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true));
        var clear=WET.north();
        cells.put(clear.below(),Blocks.SAND.defaultBlockState());
        cells.put(clear,Blocks.SEAGRASS.defaultBlockState());
        assertEquals(clear,FlamingoRules.feedCell(env,shore,WET,RandomSource.create(847)));
        assertEquals(clear,choose());
    }
}
