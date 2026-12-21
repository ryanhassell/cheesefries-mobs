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

class RaccoonClimbTests {
    @BeforeAll static void setup() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }
    private final BlockPos feet=new BlockPos(0,66,0);
    private final HashMap<BlockPos,BlockState> cells=new HashMap<>();
    private BlockPos missing;
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->{
                var p=(BlockPos)args[0];
                return switch(method.getName()) {
                    case "hasChunkAt" -> !p.equals(missing);
                    case "getBlockState" -> {
                        assertNotEquals(missing,p);
                        yield cells.getOrDefault(p,(p.getY()<66?Blocks.PODZOL:Blocks.AIR).defaultBlockState());
                    }
                    default -> throw new AssertionError(method);
                };
            });
    private void trunk(Direction side,BlockState state) {
        cells.clear();
        for(int y=0;y<3;y++) cells.put(feet.relative(side).above(y),state);
    }

    @Test void requiresRootedUprightTrunkAndClearReturn() {
        for(var side:Direction.Plane.HORIZONTAL) {
            for(var log:List.of(Blocks.OAK_LOG,Blocks.DARK_OAK_LOG,Blocks.BIRCH_LOG,Blocks.SPRUCE_LOG)) {
                trunk(side,log.defaultBlockState());
                assertTrue(RaccoonClimb.clear(level,feet,side));
                cells.remove(feet.relative(side).above(2));
                assertFalse(RaccoonClimb.clear(level,feet,side));
            }
            trunk(side,Blocks.STRIPPED_OAK_LOG.defaultBlockState());
            assertFalse(RaccoonClimb.clear(level,feet,side));
            trunk(side,Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS,Direction.Axis.X));
            assertFalse(RaccoonClimb.clear(level,feet,side));
            for(var pos:List.of(feet.below(),feet.relative(side).below(),feet,feet.above(2),
                    feet.relative(side.getClockWise()).above(),feet.relative(side.getOpposite()))) {
                trunk(side,Blocks.OAK_LOG.defaultBlockState());
                cells.put(pos,Blocks.WATER.defaultBlockState());
                assertFalse(RaccoonClimb.clear(level,feet,side));
            }
            trunk(side,Blocks.OAK_LOG.defaultBlockState());
            missing=feet.relative(side.getCounterClockWise());
            assertFalse(RaccoonClimb.clear(level,feet,side));
            missing=null;
        }
    }

    @Test void shortStepsReturnToTheSameCellWithTailRoom() {
        for(double start:new double[]{.48,.5,.62,.78}) {
            double last=start,y=0;
            for(int t=1;t<=RaccoonClimb.END;t++) {
                double gap=RaccoonClimb.distance(start,t),height=RaccoonClimb.height(t);
                assertTrue(gap>=.30&&gap<.8&&height>=0&&height<=1.25);
                assertTrue(Math.hypot(gap-last,height-y)<.09);
                last=gap;y=height;
            }
            assertEquals(0,y);
            assertTrue(last>=.68);
        }
    }
}
