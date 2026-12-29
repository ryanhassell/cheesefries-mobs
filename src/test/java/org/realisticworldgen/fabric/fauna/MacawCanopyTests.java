package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MacawCanopyTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }
    private final BlockPos crown=new BlockPos(15,95,-16);
    private final HashMap<BlockPos,BlockState> map=new HashMap<>();
    private boolean edge;
    private int reads;
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->{
        var p=(BlockPos)args[0];
        boolean loaded=!edge||p.getX()<16&&p.getZ()>=-16;
        return switch(method.getName()) {
            case "hasChunkAt" -> loaded;
            case "getBlockState" -> {
                assertTrue(loaded);
                reads++;
                yield map.getOrDefault(p,Blocks.AIR.defaultBlockState());
            }
            default -> throw new AssertionError(method.getName());
        };
    });

    @Test void eachColumnSupportsOneMacawAtItsRealHeight() {
        for(int i=-3;i<=3;i++)for(int j=-3;j<=3;j++) {
            var top=crown.offset(i,Math.floorMod(i+j,2),j);
            map.put(top.below(),Blocks.JUNGLE_LEAVES.defaultBlockState());
            map.put(top.below(4),Blocks.OAK_LEAVES.defaultBlockState());
        }
        var seats=MacawCanopy.seats(level,crown,20);
        assertEquals(20,seats.size());
        assertEquals(crown,seats.getFirst().air());
        assertEquals(seats,MacawCanopy.seats(level,crown,20));
        assertEquals(seats.subList(0,8),MacawCanopy.seats(level,crown,8));
        var used=new HashSet<BlockPos>();
        for(var seat:seats) {
            assertEquals(Direction.UP,seat.face());
            assertTrue(used.add(seat.air().atY(0)));
            assertTrue(map.get(seat.air().below()).is(Blocks.JUNGLE_LEAVES));
        }
        edge=true;
        assertEquals(16,MacawCanopy.seats(level,crown,20).size());
    }

    @Test void onlyDryFoliageWithHeadroomIsUsableAndSearchIsLocal() {
        var foliage=Blocks.JUNGLE_LEAVES.defaultBlockState();
        for(var ground:List.of(Blocks.STONE,Blocks.JUNGLE_LOG,Blocks.CLAY,Blocks.GRASS_BLOCK,Blocks.AIR)) {
            map.put(crown.below(),ground.defaultBlockState());
            assertFalse(MacawCanopy.holds(level,crown));
        }
        map.put(crown.below(),foliage.setValue(BlockStateProperties.WATERLOGGED,true));
        assertFalse(MacawCanopy.holds(level,crown));
        map.put(crown.below(),foliage);
        for(var p:List.of(crown,crown.above())) {
            map.put(p,Blocks.WATER.defaultBlockState());
            assertFalse(MacawCanopy.holds(level,crown));
            map.put(p,Blocks.STONE.defaultBlockState());
            assertFalse(MacawCanopy.holds(level,crown));
            map.remove(p);
        }
        assertTrue(MacawCanopy.holds(level,crown));
        map.clear();
        map.put(crown.east(4).below(),foliage);
        reads=0;
        assertTrue(MacawCanopy.seats(level,crown,20).isEmpty());
        assertTrue(reads<=49*5);
    }

    @Test void aBranchBlocksArrivalButLeavesPerchedBirdsAndTheirSeatsAlone() {
        var leaves=Blocks.JUNGLE_LEAVES.defaultBlockState();
        var nearby=crown.south(3);
        map.put(crown.below(),leaves);
        map.put(nearby.below(),leaves);
        assertEquals(crown,MacawCanopy.landing(level,crown));
        for(int dy=2;dy<=6;dy++) {
            map.put(crown.above(dy),Blocks.JUNGLE_LOG.defaultBlockState());
            assertTrue(MacawCanopy.holds(level,crown));
            assertEquals(crown,MacawCanopy.seats(level,crown,1).getFirst().air());
            assertEquals(nearby,MacawCanopy.landing(level,crown));
            map.remove(crown.above(dy));
        }
        assertEquals(crown,MacawCanopy.landing(level,crown));
    }

    @Test void returnChecksOnlyTheLocalApproachAndLoadedAlternatives() {
        map.put(crown.below(),Blocks.JUNGLE_LEAVES.defaultBlockState());
        map.put(crown.above(7),Blocks.JUNGLE_LOG.defaultBlockState());
        map.put(crown.above(2),Blocks.VINE.defaultBlockState());
        assertEquals(crown,MacawCanopy.landing(level,crown));
        map.put(crown.above(2),Blocks.JUNGLE_LOG.defaultBlockState());
        map.put(crown.east().below(),Blocks.JUNGLE_LEAVES.defaultBlockState());
        edge=true;
        assertNull(MacawCanopy.landing(level,crown));
        edge=false;
        assertEquals(crown.east(),MacawCanopy.landing(level,crown));
    }
}
