package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BatSightTests {
    @BeforeAll static void setup() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final BlockPos HOME=new BlockPos(-16,116,-1),CELL=HOME.above(5);
    private boolean loaded=true;
    private int reads;
    private final LevelReader room=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->switch(method.getName()) {
                case "hasChunksAt" -> loaded;
                case "getBlockState" -> {
                    assertTrue(loaded);
                    reads++;
                    var p=(BlockPos)args[0];
                    yield (p.equals(CELL.above())||p.equals(HOME.above(2).east())?Blocks.STONE:Blocks.AIR).defaultBlockState();
                }
                default -> throw new AssertionError(method);
            });

    @Test void rotatedHeadAndPartialLastGroup() {
        var base=Vec3.atBottomCenterOf(CELL);
        var eye=base.add(3,-9,2);
        int i=4;
        for(double x:new double[]{-.247,.247})for(double z:new double[]{-.247,.247}) {
            var at=base.add(x,.816,z);
            for(int seed=0;seed<128;seed++) {
                assertTrue(BatSight.aimed(CELL,eye,eye.lerp(at,1.01),seed,4,i+1));
                assertFalse(BatSight.aimed(CELL,eye,eye.lerp(at,1.01),seed,4,i));
                assertFalse(BatSight.aimed(CELL,eye,eye.lerp(at,.9),seed,4,i+1));
            }
            i++;
        }
        var strip=base.add(-.247,0,-.067);
        assertFalse(BatSight.aimed(CELL,strip.add(0,-2,0),strip.add(0,1,0),0,0,4));
        var edge=base.add(-.14,0,-.247);
        assertTrue(BatSight.aimed(CELL,edge.add(0,-2,0),edge.add(0,1,0),0,0,1));
        assertFalse(BatSight.aimed(CELL,edge.add(0,-2,0),edge.add(0,1,0),8,0,1));
    }

    @Test void aRealPerchNeedsARemainingMember() {
        assertEquals(4,BatSight.firstMember(room,HOME,CELL,8));
        assertEquals(4,BatSight.firstMember(room,HOME,CELL,5));
        assertEquals(-1,BatSight.firstMember(room,HOME,CELL,4));
        assertEquals(-1,BatSight.firstMember(room,HOME,CELL.west(),120));
        assertEquals(-1,BatSight.firstMember(room,HOME,CELL.above(),120));
    }

    @Test void neverReadBeyondLoadedLocalPrefix() {
        assertEquals(-1,BatSight.firstMember(room,HOME,HOME.above(11),112));
        loaded=false;
        for(var target:List.of(CELL.west(),CELL.north(),CELL.east(),CELL.south()))
            assertEquals(-1,BatSight.firstMember(room,HOME,target,112));
        assertEquals(0,reads);
    }
}
