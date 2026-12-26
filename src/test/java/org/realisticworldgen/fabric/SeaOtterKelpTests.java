package org.realisticworldgen.fabric;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SeaOtterKelpTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final BlockPos origin=new BlockPos(0,86,0);
    private final Map<BlockPos,Block> bed=new HashMap<>();
    private int checks,reads;
    private boolean westLoaded;
    private final LevelReader pool=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->{
                    checks++;
                    yield loaded((int)args[0],(int)args[1]);
                }
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertTrue(loaded(p.getX()>>4,p.getZ()>>4),"unloaded read "+p);
                    reads++;
                    yield bed.getOrDefault(p,Blocks.WATER).defaultBlockState();
                }
                default->throw new AssertionError(m);
            });

    private boolean loaded(int x,int z) {
        return z==0&&(x==0||westLoaded&&x==-1);
    }

    @Test void motherLeavesHerPupAtTheNearestAvailableStipe() {
        var west=origin.west().below();
        var east=origin.east(2).below();
        bed.put(west,Blocks.KELP);
        bed.put(east,Blocks.KELP_PLANT);
        bed.put(origin.south(3).below(),Blocks.KELP);
        assertEquals(east,SeaOtter.findKelp(pool,origin,86.88,SeaOtter.PUP_KELP));
        westLoaded=true;
        assertEquals(west,SeaOtter.findKelp(pool,origin,86.88,SeaOtter.PUP_KELP));
        westLoaded=false;
        assertEquals(east,SeaOtter.findKelp(pool,origin,86.88,SeaOtter.PUP_KELP));
    }

    @Test void searchStaysInsideLoadedWaterAtBothRadii() {
        for(int reach:new int[]{SeaOtter.PUP_KELP,SeaOtter.KELP_LOOK}) {
            checks=reads=0;
            bed.clear();
            bed.put(origin.east(reach+1).below(),Blocks.KELP);
            assertNull(SeaOtter.findKelp(pool,origin,86.88,reach));
            assertTrue(checks<=(2*reach+1)*(2*reach+1));
            assertTrue(reads<=5*(reach+1)*(reach+1));
            var edge=origin.east(reach).below();
            bed.put(edge,Blocks.KELP);
            assertEquals(edge,SeaOtter.findKelp(pool,origin,86.88,reach));
            bed.put(edge,Blocks.STONE);
            bed.put(edge.below(),Blocks.KELP);
            assertNull(SeaOtter.findKelp(pool,origin,86.88,reach));
        }
    }
}
