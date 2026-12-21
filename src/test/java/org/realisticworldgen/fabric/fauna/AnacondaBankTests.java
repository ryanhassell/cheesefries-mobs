package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AnacondaBankTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final BlockPos bank=new BlockPos(16,70,-16);
    private final Vec3 water=Vec3.atBottomCenterOf(bank.west()).add(0,-.28,0);
    private BlockPos changed;
    private BlockState replacement;
    private boolean shaded,missing;
    private final LevelReader shore=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->{
                BlockPos pos=(BlockPos)args[0];
                if(method.getName().equals("hasChunkAt"))return !missing||pos.getX()<16;
                assertTrue(!missing||pos.getX()<16,"unloaded bank read");
                return switch(method.getName()) {
                    case "canSeeSky"->!shaded;
                    case "getBlockState"->pos.equals(changed)?replacement:
                            (pos.getY()>=70?Blocks.AIR:pos.getX()<16?Blocks.WATER:Blocks.GRASS_BLOCK).defaultBlockState();
                    default->throw new AssertionError(method);
                };
            });

    @Test void shortWaterRouteAndDryReloadAgreeOnOneBed() {
        var swim=AnacondaBank.find(shore,water,true);
        assertNotNull(swim);
        assertEquals(Direction.EAST,swim.dir());
        assertEquals(bank.east(),swim.bed());
        var feet=Vec3.atBottomCenterOf(swim.bed());
        assertEquals(swim.bed(),AnacondaBank.find(shore,feet,false).bed());
        assertTrue(swim.contains(water));
        assertTrue(swim.contains(feet));
        assertFalse(swim.contains(water.add(0,0,.6)));
        assertFalse(swim.contains(water.add(0,-1,0)));
        assertFalse(swim.contains(feet.add(100,0,0)));
        assertNotNull(AnacondaBank.find(shore,water.add(-2,0,0),true));
        assertNull(AnacondaBank.find(shore,water.add(-3,0,0),true));
    }

    @Test void currentObstacleOrUnsupportedFlankCancelsTheExit() {
        var route=AnacondaBank.find(shore,water,true);
        changed=bank.west().below();
        replacement=Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,1);
        assertFalse(route.clear(shore));
        changed=bank.east().north();
        replacement=Blocks.STONE.defaultBlockState();
        assertFalse(route.clear(shore));
        changed=bank.below();
        replacement=Blocks.MAGMA_BLOCK.defaultBlockState();
        assertFalse(route.clear(shore));
        changed=bank.east().south().below();
        replacement=Blocks.AIR.defaultBlockState();
        assertFalse(route.clear(shore));
    }

    @Test void skipShadeAndUnloadedBanks() {
        shaded=true;
        assertNull(AnacondaBank.find(shore,water,true));
        shaded=false;
        missing=true;
        assertNull(AnacondaBank.find(shore,water,true));
    }
}
