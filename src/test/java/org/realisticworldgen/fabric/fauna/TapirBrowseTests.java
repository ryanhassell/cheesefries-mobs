package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.*;

class TapirBrowseTests {
    private static final BlockPos FERN=new BlockPos(-16,64,15);
    private static final Vec3 CENTER=Vec3.atBottomCenterOf(FERN);

    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static LevelReader bank(BlockPos changed,Block block) {
        return (LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),new Class<?>[]{LevelReader.class},
                (proxy,method,args)->switch(method.getName()) {
                    case "hasChunkAt" -> block!=null||!changed.equals(args[0]);
                    case "getBlockState" -> {
                        var pos=(BlockPos)args[0];
                        if(pos.equals(changed)) {
                            assertNotNull(block,"unloaded neighbour read");
                            yield block.defaultBlockState();
                        }
                        yield (pos.equals(FERN)?Blocks.FERN:pos.getY()<FERN.getY()?Blocks.DIRT:Blocks.AIR).defaultBlockState();
                    }
                    default -> throw new AssertionError(method);
                });
    }

    private static boolean facingPlant(LevelReader level,Vec3 feet) {
        return Tapir.reachable(level,feet,FERN,Tapir.bearing(feet,FERN));
    }

    @Test void noSwingThroughAWallEvenWhenTheFinalHeadingIsClear() {
        for(var dir:Direction.Plane.HORIZONTAL) {
            var feet=CENTER.relative(dir,-1);
            var wall=bank(FERN.relative(dir.getClockWise()),Blocks.OAK_LOG);
            assertTrue(facingPlant(wall,feet));
            assertFalse(Tapir.reachable(wall,feet,FERN,dir.toYRot()+31));
            assertTrue(Tapir.reachable(wall,feet,FERN,dir.toYRot()-31));
        }
    }

    @Test void levelPlantsUnderTheNoseInEveryDirection() {
        var clear=bank(FERN,Blocks.FERN);
        for(var dir:Direction.Plane.HORIZONTAL) {
            var feet=CENTER.relative(dir,-1);
            assertEquals(0,Mth.wrapDegrees(Tapir.bearing(feet,FERN)-dir.toYRot()),.01);
            assertTrue(facingPlant(clear,feet));
            assertTrue(facingPlant(clear,feet.relative(dir.getClockWise(),1)));
            assertTrue(facingPlant(clear,CENTER.relative(dir,-1.50)));
            assertFalse(facingPlant(clear,CENTER.relative(dir,-1.51)));
            assertFalse(facingPlant(clear,CENTER.relative(dir,-.96)));
            assertFalse(facingPlant(clear,feet.add(0,.5,0)));
            assertFalse(facingPlant(clear,feet.add(0,-.5,0)));
        }
    }

    @Test void edibleUnderstoryOnly() {
        var feet=CENTER.add(0,0,-1);
        for(var plant:new Block[]{Blocks.SHORT_GRASS,Blocks.TALL_GRASS,Blocks.FERN,Blocks.LARGE_FERN})
            assertTrue(facingPlant(bank(FERN,plant),feet));
        for(var other:new Block[]{Blocks.AIR,Blocks.WHEAT,Blocks.SWEET_BERRY_BUSH,Blocks.WATER,Blocks.LEAF_LITTER,Blocks.STONE})
            assertFalse(facingPlant(bank(FERN,other),feet));
        assertTrue(facingPlant(bank(FERN.above(),Blocks.LARGE_FERN),feet));
        assertTrue(facingPlant(bank(FERN.north(),Blocks.LEAF_LITTER),feet));
    }

    @Test void theWholeSniffAndLiftMustBeClearAndLoaded() {
        var feet=CENTER.add(0,0,-1);
        assertFalse(facingPlant(bank(FERN.below(),Blocks.AIR),feet));
        assertFalse(facingPlant(bank(FERN,null),feet));
        for(var p:new BlockPos[]{FERN.above(),FERN.south(),FERN.south().above(),FERN.north().above()}) {
            assertFalse(facingPlant(bank(p,Blocks.OAK_LOG),feet));
            assertFalse(facingPlant(bank(p,Blocks.WATER),feet));
            assertFalse(facingPlant(bank(p,null),feet));
        }
    }
}
