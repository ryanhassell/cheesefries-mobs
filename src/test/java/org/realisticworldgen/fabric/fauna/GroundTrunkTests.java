package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GroundTrunkTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final Map<BlockPos,Block> cells=new HashMap<>();
    private final Set<BlockPos> reads=new HashSet<>();
    private boolean east=true;
    private int checks;
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->switch(method.getName()) {
                case "hasChunk"->{checks++;yield east||(int)args[0]<0;}
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertEquals(64,p.getY());
                    assertTrue(east||p.getX()<0,"unloaded column");
                    assertTrue(reads.add(p.immutable()),"duplicate block read");
                    yield cells.getOrDefault(p,Blocks.AIR).defaultBlockState();
                }
                default->throw new AssertionError(method);
            });

    private List<BlockPos> seek(BlockPos feet,int radius,int accept) {
        var moves=new ArrayList<BlockPos>();
        reads.clear();
        checks=0;
        CanopyMob.seekTrunk(level,feet,radius,s->s.is(Blocks.OAK_LOG),p->{
            moves.add(p.immutable());
            return moves.size()==accept;
        });
        return moves;
    }

    @Test void openGroundReadsOneDiamondIncludingTheAdjacentRing() {
        for(int r:new int[]{6,7}) {
            assertTrue(seek(new BlockPos(-1,64,15),r,1).isEmpty());
            assertEquals(1+2*(r+1)*(r+2),reads.size());
            assertEquals(4,checks);
        }
    }

    @Test void stillTriesEachAirCellOnceInVanillaOrderUntilAccepted() {
        var feet=new BlockPos(0,64,0);
        cells.put(feet.west(2),Blocks.OAK_LOG);
        cells.put(feet.north(2),Blocks.OAK_LOG);
        cells.put(feet.south(2),Blocks.OAK_LOG);
        cells.put(feet.west().north(),Blocks.OAK_LOG);
        cells.put(feet.south(),Blocks.STONE);
        for(int r:new int[]{6,7}) {
            var expected=new ArrayList<BlockPos>();
            for(var p:BlockPos.withinManhattan(feet,r)) {
                if(p.getY()!=feet.getY()||cells.containsKey(p))continue;
                for(var d:Direction.Plane.HORIZONTAL)if(cells.get(p.relative(d))==Blocks.OAK_LOG) {
                    expected.add(p.immutable());
                    break;
                }
            }
            assertTrue(expected.size()>2);
            assertEquals(expected,seek(feet,r,0));
            assertEquals(expected.subList(0,2),seek(feet,r,2));
        }
    }

    @Test void outerLogReachRemainsSpeciesSpecific() {
        var feet=new BlockPos(8,64,8);
        cells.put(feet.east(8),Blocks.OAK_LOG);
        assertEquals(List.of(),seek(feet,6,1));
        assertEquals(List.of(feet.east(7)),seek(feet,7,1));
    }

    @Test void edgeAvailabilityAndChangedBlocksAreFreshEverySearch() {
        var feet=new BlockPos(-2,64,0);
        cells.put(feet.east(2),Blocks.OAK_LOG);
        for(boolean loaded:new boolean[]{false,true,false,true}) {
            east=loaded;
            assertEquals(loaded?List.of(feet.east()):List.of(),seek(feet,6,1));
            assertTrue(checks<=4);
        }
        cells.clear();
        assertTrue(seek(feet,6,1).isEmpty());
    }
}
