package org.realisticworldgen.fabric;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.bird.Nests;

import static org.junit.jupiter.api.Assertions.*;

class HeronBoundaryTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private boolean all;
    private int reads;
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunk"->all||(int)args[0]==-1&&(int)args[1]==0;
                case "hasChunkAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertTrue(((LevelReader)proxy).hasChunkAt(p),"unloaded read at "+p);
                    reads++;
                    yield (p.getY()==79?Blocks.STONE:Blocks.AIR).defaultBlockState();
                }
                default->throw new AssertionError(m);
            });

    @Test void returningToAnUnloadedNestWaitsForItsChunk() {
        var nest=new BlockPos(0,80,15);
        assertFalse(Heron.loadedNest(level,null));
        assertFalse(Heron.loadedNest(level,nest));
        assertFalse(Heron.canPerch(level,nest));
        assertEquals(0,reads);
        all=true;
        assertTrue(Heron.loadedNest(level,nest));
        assertTrue(Heron.canPerch(level,nest));
    }

    @Test void colonyAcrossChunkEdgeCanStillOfferALocalBranch() {
        var anchor=new BlockPos(0,80,8);
        var taken=List.of(anchor);
        var perch=Nests.spread(anchor,Nests.SPREAD,Nests.APART,taken,p->Heron.canPerch(level,p),RandomSource.create(847));
        assertNotNull(perch);
        assertTrue(level.hasChunkAt(perch));
        assertTrue(Nests.clear(perch,Nests.APART,taken));
    }

    @Test void noCanopySkipsMissingColumnsAndPreservesTheDrawSequence() {
        var feet=new Vec3(-.5,64,15.5);
        var random=RandomSource.create(99);
        assertNull(Heron.canopy(level,feet,random,List.of()));
        assertTrue(reads<12*28);
        int next=random.nextInt();
        all=true;
        reads=0;
        random=RandomSource.create(99);
        assertNull(Heron.canopy(level,feet,random,List.of()));
        assertEquals(12*28,reads);
        assertEquals(next,random.nextInt());
    }
}
