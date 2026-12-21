package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PelagicWaterTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    // No data-pack tags are bound in the unit bootstrap.
    private final PelagicWater sea=new PelagicWater(s->s.is(Fluids.WATER));
    private final BlockPos top=new BlockPos(-1,64,15);
    private final Map<BlockPos,BlockState> cells=new HashMap<>();
    private boolean sky=true;
    private int checks,reads,missing=Integer.MAX_VALUE;
    private final LevelAccessor level=(LevelAccessor)Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(),
            new Class<?>[]{LevelAccessor.class},(proxy,m,args)->switch(m.getName()) {
                case "hasChunk"->{checks++;yield (int)args[0]!=missing;}
                case "getBlockState"->{
                    var p=(BlockPos)args[0];
                    assertNotEquals(missing,p.getX()>>4);
                    reads++;
                    yield cells.getOrDefault(p,(p.getY()<64?Blocks.WATER:Blocks.AIR).defaultBlockState());
                }
                case "getFluidState"->throw new AssertionError("second lookup for fluid");
                case "canSeeSky"->sky;
                default->{
                    if(m.isDefault())yield InvocationHandler.invokeDefault(proxy,m,args);
                    throw new AssertionError(m);
                }
            });

    @Test void deepColumnChecksOnceAndStopsAtEachLimit() {
        for(int limit:new int[]{48,49}) {
            checks=reads=0;
            assertEquals(limit,sea.depth(level,top.below(60),limit));
            assertEquals(1,checks);
            assertEquals(limit,reads);
        }
    }

    @Test void sunfishCanSurfaceAtFortyEightButNotFortyNine() {
        assertEquals(64,Sunfish.surface(level,top.below(48),sea));
        assertEquals(5,checks);
        assertEquals(Integer.MIN_VALUE,Sunfish.surface(level,top.below(49),sea));
        assertEquals(Integer.MIN_VALUE,Sunfish.surface(level,top,sea));
        sky=false;
        assertEquals(Integer.MIN_VALUE,Sunfish.surface(level,top.below(20),sea));
    }

    @Test void waterTagAloneDoesNotOverrideCollision() {
        var fish=top.below(20);
        cells.put(fish.above(4),Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,3));
        assertEquals(20,sea.depth(level,fish,48));
        cells.put(fish.above(5),Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.WATERLOGGED,true));
        assertEquals(5,sea.depth(level,fish,48));
        assertEquals(Integer.MIN_VALUE,Sunfish.surface(level,fish,sea));
    }

    @Test void missingHomeAndMissingSideAreRetriedNextProbe() {
        var fish=top.below(32);
        missing=-1;
        assertSame(HatchetfishDepth.DARK,Hatchetfish.overhead(level,fish,6000,false));
        assertEquals(Integer.MIN_VALUE,Sunfish.surface(level,fish,sea));
        assertEquals(0,reads);
        missing=0;
        assertEquals(Integer.MIN_VALUE,Sunfish.surface(level,fish,sea));
        missing=Integer.MAX_VALUE;
        assertEquals(64,Sunfish.surface(level,fish,sea));
        for(var d:Direction.Plane.HORIZONTAL)for(int dy=0;dy<=2;dy++) {
            cells.put(top.relative(d).below(dy),Blocks.STONE.defaultBlockState());
            assertEquals(Integer.MIN_VALUE,Sunfish.surface(level,fish,sea));
            cells.clear();
        }
    }
}
