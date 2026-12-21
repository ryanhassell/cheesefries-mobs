package org.realisticworldgen.fabric;

import java.lang.reflect.Proxy;
import java.util.function.BiPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BeaverPondBoundaryTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** Supply the log tag locally without rebinding the registry for other tests. */
    private static void strip(int x,int z,BiPredicate<Integer,Integer> loaded,int expectedColumns) {
        var trunk=new BlockPos(x,64,z);
        var log=new BlockState(Blocks.OAK_LOG,new Property<?>[]{RotatedPillarBlock.AXIS},new Comparable<?>[]{Direction.Axis.X}) {
            @Override public boolean is(TagKey<Block> tag) {return tag==BlockTags.LOGS;}
        };
        var empty=new BlockState(Blocks.AIR,new Property<?>[0],new Comparable<?>[0]) {
            @Override public boolean is(TagKey<Block> tag) {return false;}
        };
        int[] reads={0},writes={0},checks={0};
        var level=(LevelAccessor)Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(),new Class<?>[]{LevelAccessor.class},
                (proxy,method,args)->switch(method.getName()) {
                    case "hasChunkAt" -> {
                        checks[0]++;
                        yield loaded.test((int)args[0]>>4,(int)args[1]>>4);
                    }
                    case "getBlockState" -> {
                        var pos=(BlockPos)args[0];
                        assertTrue(loaded.test(pos.getX()>>4,pos.getZ()>>4),pos::toString);
                        reads[0]++;
                        yield pos.getX()==x&&pos.getZ()==z&&pos.getY()>=64&&pos.getY()<70?log:empty;
                    }
                    case "setBlock" -> {
                        assertEquals(trunk.above(writes[0]++),args[0]);
                        assertSame(Blocks.STRIPPED_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS,Direction.Axis.X),args[1]);
                        yield true;
                    }
                    default -> throw new AssertionError(method);
                });
        BeaverPond.drown(level,trunk);
        assertEquals(expectedColumns==0?0:6,writes[0]);
        // The trunk itself takes seven probes. Each loaded column contributes four heights per log.
        assertEquals(expectedColumns==0?0:7+6*4*expectedColumns,reads[0]);
        assertTrue(checks[0]<=26,"Do not recheck every height");
    }

    @Test void bankInsideOneBlockMargin() {strip(14,8,(x,z)->x==0,20);}
    @Test void negativeChunkEdge() {strip(-2,8,(x,z)->x==-1,20);}
    @Test void onlyDiagonalMissing() {strip(14,14,(x,z)->x==0||z==0,24);}
    @Test void loadedAcrossCorner() {strip(14,14,(x,z)->true,25);}
    @Test void trunkUnavailable() {strip(14,8,(x,z)->false,0);}
}
