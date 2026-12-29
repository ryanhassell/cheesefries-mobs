package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GopherHostTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final BlockPos opening=new BlockPos(-16,64,15);
    private final Block[] layer=new Block[10];
    private int reads,min=-64;
    private boolean loaded=true;
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->switch(method.getName()) {
                case "hasChunkAt" -> {assertEquals(opening.below(),args[0]);yield loaded;}
                case "getMinY" -> min;
                case "getBlockState" -> {
                    var p=(BlockPos)args[0];
                    assertTrue(loaded&&p.getY()>=min);
                    assertEquals(opening.below(2+reads),p);
                    assertTrue(++reads<=7);
                    yield layer[reads+1].defaultBlockState();
                }
                default -> throw new AssertionError(method);
            });

    private BurrowSpoil sample() {
        reads=0;
        return BurrowSpoil.sample(level,opening.below(),Direction.UP,GopherChips.LAST_DEPTH-1);
    }

    @Test void mixedCoverAndTheNearestRockThroughEightOnly() {
        for(int d=2;d<=8;d++) {
            for(int i=2;i<d;i++)layer[i]=i%2==0?Blocks.CLAY:Blocks.DIRT;
            layer[d]=Blocks.SANDSTONE;
            layer[d+1]=Blocks.CALCITE;
            var hit=sample();
            assertSame(Blocks.SANDSTONE,hit.chips().getState().getBlock());
            assertEquals(opening,BlockPos.containing(hit.point()));
            assertEquals(d-1,reads);
        }
        layer[8]=Blocks.DIRT;
        assertNull(sample());
        assertEquals(7,reads);
        layer[5]=Blocks.RED_SANDSTONE;
        reads=0;
        assertNull(BurrowSpoil.sample(level,opening.below(),Direction.UP));
        assertEquals(3,reads);
    }

    @Test void noHintThroughWaterVoidsStructuresOrAnOreFace() {
        Arrays.fill(layer,Blocks.DIRT);
        layer[8]=Blocks.CALCITE;
        for(var stop:List.of(Blocks.WATER,Blocks.LAVA,Blocks.AIR,Blocks.GLASS,Blocks.OAK_PLANKS,Blocks.CHEST,
                Blocks.SUSPICIOUS_GRAVEL,Blocks.COAL_ORE,Blocks.IRON_ORE,Blocks.DIAMOND_ORE)) {
            layer[6]=stop;
            assertNull(sample(),stop.toString());
            assertEquals(5,reads);
        }
        layer[6]=Blocks.DIRT;
        assertSame(Blocks.CALCITE,sample().chips().getState().getBlock());
    }

    @Test void unloadedOrBelowTheFloorNeverRead() {
        Arrays.fill(layer,Blocks.DIRT);
        layer[8]=Blocks.CALCITE;
        loaded=false;
        assertNull(sample());
        assertEquals(0,reads);
        loaded=true;
        min=opening.getY()-7;
        assertNull(sample());
        assertEquals(6,reads);
    }
}
