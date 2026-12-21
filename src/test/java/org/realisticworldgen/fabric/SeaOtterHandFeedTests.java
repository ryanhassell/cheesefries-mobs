package org.realisticworldgen.fabric;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SeaOtterHandFeedTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final BlockPos at=new BlockPos(15,7,15);
    private Block below=Blocks.WATER,over=Blocks.AIR;
    private boolean loaded=true;
    private int reads;
    private final LevelReader pool=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunkAt"->InvocationHandler.invokeDefault(proxy,m,args);
                case "hasChunk"->loaded;
                case "getBlockState"->{
                    BlockPos p=(BlockPos)args[0];
                    assertTrue(loaded&&(p.equals(at)||p.equals(at.above())));
                    reads++;
                    yield (p.equals(at)?below:over).defaultBlockState();
                }
                default->throw new AssertionError(m);
            });

    @Test void needsOpenWaterInItsOwnColumn() {
        assertTrue(SeaOtterGoals.Eat.openSurface(pool,at,7.64));
        assertEquals(2,reads);
        for(var roof:new Block[]{Blocks.ICE,Blocks.STONE,Blocks.WATER}) {
            over=roof;
            assertFalse(SeaOtterGoals.Eat.openSurface(pool,at,7.64));
        }
        over=Blocks.AIR;
        for(var floor:new Block[]{Blocks.STONE,Blocks.AIR,Blocks.LAVA}) {
            below=floor;
            assertFalse(SeaOtterGoals.Eat.openSurface(pool,at,7.64));
        }
    }

    @Test void unloadedOrTooDeepSkipsBlockReads() {
        assertFalse(SeaOtterGoals.Eat.openSurface(pool,at,7.1));
        loaded=false;
        assertFalse(SeaOtterGoals.Eat.openSurface(pool,at,7.64));
        assertEquals(0,reads);
    }

    @Test void acceptedOfferExpiresAndNeverOverwritesAnExistingCatch() {
        for(var act:SeaOtter.Act.values())for(var prey:SeaOtter.Prey.values()) {
            boolean idle=act==SeaOtter.Act.FLOAT&&prey==SeaOtter.Prey.NONE;
            assertEquals(idle,SeaOtter.pendingHandMeal(105,106,act,prey,true));
            assertFalse(SeaOtter.pendingHandMeal(106,106,act,prey,true));
            assertFalse(SeaOtter.pendingHandMeal(101,106,act,prey,false));
        }
    }
}
