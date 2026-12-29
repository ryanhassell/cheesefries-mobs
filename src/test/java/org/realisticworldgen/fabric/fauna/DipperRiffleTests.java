package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DipperRiffleTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final BlockPos stone=new BlockPos(-1,64,15);
    private final Map<BlockPos,BlockState> cells=new HashMap<>();
    private int missing=9,reads;
    private final LevelReader river=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->{
                var pos=(BlockPos)args[0];
                boolean loaded=(pos.getX()>>4)!=missing;
                if(method.getName().equals("hasChunkAt"))return loaded;
                if(!method.getName().equals("getBlockState"))throw new AssertionError(method);
                assertTrue(loaded,"read outside loaded bank");
                reads++;
                return cells.getOrDefault(pos,Blocks.AIR.defaultBlockState());
            });

    private BlockPos edge(BlockPos column) {
        return Dipper.riffleEdge(river,stone,new DipperForage.Columns(List.of(column),1));
    }
    private void pool(BlockPos water,int depth) {
        cells.clear();
        for(int n=0;n<depth;n++)cells.put(water.below(n),Blocks.WATER.defaultBlockState());
        cells.put(water.below(depth),Blocks.GRAVEL.defaultBlockState());
    }

    @Test void allSidesUseTheCachedWalkFootprintAndAtMostOneStepDown() {
        for(var side:Direction.Plane.HORIZONTAL)for(int down=0;down<=1;down++) {
            var water=stone.relative(side).below(down);
            for(int depth=1;depth<=Dipper.MOST_DEEP;depth++) {
                pool(water,depth);
                var beside=water.relative(side,DipperForage.SPOT_SPREAD).above();
                assertEquals(water,edge(beside));
                assertNull(edge(beside.relative(side)));
                assertNull(edge(water.above(6)));
            }
        }
        pool(stone.east().below(2),1);
        assertNull(edge(stone.east()));
    }

    @Test void aDryOrCoveredEdgeAndDeepOrWaterloggedHolesDoNotCount() {
        var p=stone.east();
        pool(p,Dipper.MOST_DEEP+1);
        assertNull(edge(p));
        pool(p,1);
        cells.put(p.above(),Blocks.ICE.defaultBlockState());
        assertNull(edge(p));
        cells.remove(p.above());
        cells.put(p.below(),Blocks.AIR.defaultBlockState());
        assertNull(edge(p));
        pool(p,1);
        cells.put(p,Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true));
        assertNull(edge(p));
        pool(p,1);
        assertEquals(p,edge(p));
        cells.remove(p);
        assertNull(edge(p));
    }

    @Test void noNewSearchOrChunkLoadsAndBoundedReads() {
        var water=stone.east();
        pool(water,1);
        assertNull(Dipper.riffleEdge(river,stone,null));
        assertNull(Dipper.riffleEdge(river,stone,new DipperForage.Columns(List.of(),0)));
        assertNull(edge(water.east(3)));
        assertEquals(0,reads);
        missing=0;
        assertNull(edge(water.east()));
        assertEquals(0,reads);
        missing=9;
        assertEquals(water,edge(water.east()));
        assertEquals(3,reads);
        reads=0;
        cells.clear();
        for(var side:Direction.Plane.HORIZONTAL)for(int d=1;d<=Dipper.MOST_DEEP+1;d++)
            cells.put(stone.relative(side).below(d),Blocks.WATER.defaultBlockState());
        assertNull(edge(stone));
        assertEquals(4*(3+Dipper.MOST_DEEP),reads);
    }
}
