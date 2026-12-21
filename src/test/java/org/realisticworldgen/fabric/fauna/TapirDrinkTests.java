package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TapirDrinkTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final Vec3 feet=new Vec3(-15.5,70,15.4);
    private final BlockPos source=new BlockPos(-16,69,16);
    private BlockState fluid=Blocks.WATER.defaultBlockState(),surface=Blocks.AIR.defaultBlockState();
    private boolean loaded=true;
    private int reads;
    private final LevelReader bank=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->{
                var p=(BlockPos)args[0];
                return switch(method.getName()) {
                    case "hasChunkAt"->loaded||p.getZ()<16;
                    case "getBlockState"->{
                        assertTrue(loaded||p.getZ()<16,"unloaded source");
                        reads++;
                        yield p.equals(source)?fluid:p.equals(source.above())?surface:Blocks.DIRT.defaultBlockState();
                    }
                    default->throw new AssertionError(method);
                };
            });

    @Test void theLipMustMeetTheOpenPartOfTheSurface() {
        assertEquals(source,Tapir.drinkSite(bank,feet,0));
        assertEquals(source,Tapir.drinkSite(bank,feet.add(0,0,-.2),0));
        assertNull(Tapir.drinkSite(bank,feet.add(0,0,-.3),0));
        assertNull(Tapir.drinkSite(bank,feet.add(0,1,0),0));
        assertNull(Tapir.drinkSite(bank,feet.add(0,-1,0),0));
        assertNull(Tapir.drinkSite(bank,feet,180));
        assertNull(Tapir.drinkSite(bank,feet.add(120,0,10),0));
    }

    @Test void skipCoveredFlowingOrMissingWater() {
        for(var block:new net.minecraft.world.level.block.Block[]{Blocks.LILY_PAD,Blocks.ICE,Blocks.STONE,Blocks.WATER}) {
            surface=block.defaultBlockState();
            assertNull(Tapir.drinkSite(bank,feet,0));
        }
        surface=Blocks.AIR.defaultBlockState();
        fluid=Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,2);
        assertNull(Tapir.drinkSite(bank,feet,0));
        fluid=Blocks.LAVA.defaultBlockState();
        assertNull(Tapir.drinkSite(bank,feet,0));
        fluid=Blocks.AIR.defaultBlockState();
        assertNull(Tapir.drinkSite(bank,feet,0));
    }

    @Test void neverReadAcrossAnUnloadedEdge() {
        loaded=false;
        assertNull(Tapir.drinkSite(bank,feet,0));
        assertEquals(0,reads);
    }
}
