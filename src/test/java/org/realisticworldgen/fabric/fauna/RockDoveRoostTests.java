package org.realisticworldgen.fabric.fauna;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RockDoveRoostTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private final BlockPos home=new BlockPos(15,64,8);
    private final Map<BlockPos,BlockState> blocks=new HashMap<>();
    private boolean eastLoaded=true,sky=true;
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->{
                if(method.getName().equals("getHeight")) {
                    assertEquals(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,args[0]);
                    int x=(int)args[1],z=(int)args[2];
                    assertTrue(eastLoaded||x<16,"unloaded height lookup");
                    assertTrue(Math.abs(home.getX()-x)+Math.abs(home.getZ()-z)<=1);
                    return blocks.keySet().stream().filter(b->b.getX()==x&&b.getZ()==z)
                            .mapToInt(BlockPos::getY).max().orElse(0)+1;
                }
                var p=(BlockPos)args[0];
                boolean loaded=eastLoaded||p.getX()<16;
                if(method.getName().equals("hasChunkAt")) return loaded;
                assertTrue(loaded,"unloaded terrain read");
                assertTrue(home.distManhattan(p)<=3,"beyond adjacent shelves");
                return switch(method.getName()) {
                    case "getBlockState"->blocks.getOrDefault(p,Blocks.AIR.defaultBlockState());
                    case "canSeeSky"->sky;
                    default->throw new AssertionError(method);
                };
            });

    private void shelf(BlockPos p) {
        blocks.put(p.below(),Blocks.SANDSTONE.defaultBlockState());
        blocks.put(p.north(),Blocks.RED_SANDSTONE.defaultBlockState());
    }

    @Test void intactHomeWinsAndRepairRestoresIt() {
        shelf(home.west());
        blocks.put(home.below(),Blocks.COBBLESTONE.defaultBlockState());
        assertEquals(home,RockDoveFlock.returnLedge(level,home));
        for(var block:java.util.List.of(Blocks.WATER,Blocks.STONE,Blocks.FIRE)) {
            blocks.put(home,block.defaultBlockState());
            assertEquals(home.west(),RockDoveFlock.returnLedge(level,home));
        }
        blocks.remove(home);
        assertEquals(home,RockDoveFlock.returnLedge(level,home));
    }

    @Test void alternateNeedsStoneWallOpenDropAndClearApproach() {
        var at=home.west();
        blocks.put(at.below(),Blocks.GRASS_BLOCK.defaultBlockState());
        assertNull(RockDoveFlock.returnLedge(level,home));
        blocks.put(at.below(),Blocks.SANDSTONE.defaultBlockState());
        assertNull(RockDoveFlock.returnLedge(level,home));
        shelf(at);
        sky=false;
        assertNull(RockDoveFlock.returnLedge(level,home));
        sky=true;
        blocks.put(at.above(),Blocks.GLASS.defaultBlockState());
        assertNull(RockDoveFlock.returnLedge(level,home));
        blocks.remove(at.above());
        assertEquals(at,RockDoveFlock.returnLedge(level,home));
        for(var d:Direction.Plane.HORIZONTAL) blocks.put(at.relative(d).below(),Blocks.DIRT.defaultBlockState());
        blocks.put(home,Blocks.WATER.defaultBlockState());
        assertNull(RockDoveFlock.returnLedge(level,home));
    }

    @Test void aRoofOverTheHomeUsesAnOpenNeighbourOrWaits() {
        blocks.put(home.below(),Blocks.SANDSTONE.defaultBlockState());
        shelf(home.east());
        blocks.put(home.above(4),Blocks.GLASS.defaultBlockState());
        assertEquals(home.east(),RockDoveFlock.returnLedge(level,home));
        eastLoaded=false;
        assertNull(RockDoveFlock.returnLedge(level,home));
        eastLoaded=true;
        blocks.put(home.east().above(6),Blocks.GLASS.defaultBlockState());
        assertNull(RockDoveFlock.returnLedge(level,home));
        blocks.remove(home.above(4));
        assertEquals(home,RockDoveFlock.returnLedge(level,home));
    }

    @Test void unloadedHomeOrAlternateWaitsForItsChunk() {
        shelf(home.east());
        eastLoaded=false;
        assertNull(RockDoveFlock.returnLedge(level,home));
        assertNull(RockDoveFlock.returnLedge(level,home.east()));
        shelf(home.west());
        assertEquals(home.west(),RockDoveFlock.returnLedge(level,home));
        eastLoaded=true;
        assertEquals(home.east(),RockDoveFlock.returnLedge(level,home.east()));
    }
}
