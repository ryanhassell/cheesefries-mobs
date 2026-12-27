package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VultureBathTests {
    @BeforeAll static void boot() {
        net.minecraft.SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }
    private final BlockPos feet=new BlockPos(15,74,-16);
    private final HashMap<BlockPos,BlockState> blocks=new HashMap<>();
    private BlockPos unloaded;
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->{
        BlockPos at=(BlockPos)args[0];
        return switch(method.getName()) {
            case "hasChunkAt" -> unloaded==null||!at.atY(unloaded.getY()).equals(unloaded);
            case "getBlockState" -> {
                if(unloaded!=null)assertNotEquals(unloaded,at.atY(unloaded.getY()));
                yield blocks.getOrDefault(at,(at.getY()<74?Blocks.STONE:Blocks.AIR).defaultBlockState());
            }
            default -> throw new AssertionError(method.getName());
        };
    });

    @Test void ironMustTouchOpenWaterAndAllowTheForwardHeadSweep() {
        for(var side:Direction.Plane.HORIZONTAL) {
            blocks.clear();
            var shore=feet.relative(side);
            blocks.put(feet.below(),Blocks.IRON_ORE.defaultBlockState());
            assertNull(VultureBath.find(level,feet));
            blocks.put(shore.below(),Blocks.WATER.defaultBlockState());
            var site=VultureBath.find(level,feet);
            assertEquals(new VultureBath.Site(feet,side),site);
            assertTrue(site.near(Vec3.atBottomCenterOf(feet)));
            assertFalse(site.near(Vec3.atBottomCenterOf(feet).add(.25,0,0)));
            assertFalse(site.near(Vec3.atBottomCenterOf(feet).add(0,.1,0)));
            var beak=shore.relative(side);
            blocks.put(beak,Blocks.OAK_FENCE.defaultBlockState());
            assertFalse(site.clear(level));
            blocks.remove(beak);
            blocks.put(shore.above(),Blocks.STONE.defaultBlockState());
            assertFalse(site.clear(level));
            blocks.remove(shore.above());
            blocks.remove(shore.below());
            assertFalse(site.clear(level));
        }
    }

    @Test void aNearbyBirdNeedsAShortLevelApproach() {
        blocks.put(feet.below(),Blocks.DEEPSLATE_IRON_ORE.defaultBlockState());
        blocks.put(feet.east().below(),Blocks.WATER.defaultBlockState());
        var site=VultureBath.find(level,feet.west(2));
        assertNotNull(site);
        assertEquals(feet,site.feet());
        assertNull(VultureBath.find(level,feet.west(3)));
        for(var bad:new BlockState[]{Blocks.AIR.defaultBlockState(),Blocks.WATER.defaultBlockState(),
                Blocks.MAGMA_BLOCK.defaultBlockState(),Blocks.CACTUS.defaultBlockState()}) {
            blocks.put(feet.west().below(),bad);
            assertNull(VultureBath.find(level,feet.west(2)));
        }
    }

    @Test void aDiagonalLandingNeedsBothDryCornersAndKeepsTheSameTwoStepLimit() {
        for(var water:Direction.Plane.HORIZONTAL) {
            blocks.clear();
            blocks.put(feet.below(),Blocks.IRON_ORE.defaultBlockState());
            blocks.put(feet.relative(water).below(),Blocks.WATER.defaultBlockState());
            var back=water.getOpposite();
            var side=water.getClockWise();
            var from=feet.relative(back).relative(side);
            assertEquals(new VultureBath.Site(feet,water),VultureBath.find(level,from));
            assertNull(VultureBath.find(level,from.relative(back)));
            assertNull(VultureBath.find(level,feet.relative(water).relative(side)));
            for(var corner:new BlockPos[]{feet.relative(back),feet.relative(side)}) {
                for(var floor:new BlockState[]{Blocks.AIR.defaultBlockState(),Blocks.WATER.defaultBlockState(),
                        Blocks.MAGMA_BLOCK.defaultBlockState(),Blocks.CAMPFIRE.defaultBlockState()}) {
                    blocks.put(corner.below(),floor);
                    assertNull(VultureBath.find(level,from));
                }
                blocks.remove(corner.below());
                unloaded=corner;
                assertNull(VultureBath.find(level,from));
                unloaded=null;
            }
        }
    }

    @Test void ordinaryRedStoneSubmergedOreAndMissingColumnsAreNotBaths() {
        blocks.put(feet.east().below(),Blocks.WATER.defaultBlockState());
        for(var rock:new BlockState[]{Blocks.RED_SANDSTONE.defaultBlockState(),Blocks.GRANITE.defaultBlockState(),
                Blocks.REDSTONE_ORE.defaultBlockState(),Blocks.RAW_IRON_BLOCK.defaultBlockState()}) {
            blocks.put(feet.below(),rock);
            assertNull(VultureBath.find(level,feet));
        }
        blocks.put(feet.below(),Blocks.IRON_ORE.defaultBlockState());
        blocks.put(feet,Blocks.WATER.defaultBlockState());
        assertNull(VultureBath.find(level,feet));
        blocks.remove(feet);
        for(var pos:new BlockPos[]{feet,feet.east().below(),feet.south(),feet.east(2)}) {
            unloaded=pos;
            assertNull(VultureBath.find(level,feet));
        }
    }
}
