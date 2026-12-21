package org.realisticworldgen.fabric.mob;

import java.lang.reflect.Proxy;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DustRollSiteTests {
    private static final BlockPos CELL=new BlockPos(-1,65,15);

    @BeforeAll static void boot() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static BlockGetter site(Block floor,Block feet,Block head) {
        return (BlockGetter)Proxy.newProxyInstance(BlockGetter.class.getClassLoader(),new Class<?>[]{BlockGetter.class},
                (proxy,method,args)->{
                    if(!method.getName().equals("getBlockState"))throw new AssertionError(method);
                    var at=(BlockPos)args[0];
                    assertEquals(CELL.getX(),at.getX());
                    assertEquals(CELL.getZ(),at.getZ());
                    return switch(at.getY()-CELL.getY()) {
                        case -1->floor.defaultBlockState();
                        case 0->feet.defaultBlockState();
                        case 1->head.defaultBlockState();
                        default->throw new AssertionError(at);
                    };
                });
    }

    @Test void floorTracksTheCurrentSurface() {
        for(var ground:new Block[]{Blocks.SAND,Blocks.RED_SAND,Blocks.DIRT,Blocks.COARSE_DIRT,Blocks.GRAVEL})
            assertSame(ground.defaultBlockState(),DustRollGoal.dustFloor(site(ground,Blocks.AIR,Blocks.AIR),CELL));
    }

    @Test void missingOrReplacedGroundStopsTheRoll() {
        assertNull(DustRollGoal.dustFloor(null,CELL));
        assertNull(DustRollGoal.dustFloor(site(Blocks.GRASS_BLOCK,Blocks.AIR,Blocks.AIR),CELL));
        assertNull(DustRollGoal.dustFloor(site(Blocks.AIR,Blocks.AIR,Blocks.AIR),CELL));
    }

    @Test void waterAndNewRoofRejectThePatch() {
        assertNull(DustRollGoal.dustFloor(site(Blocks.SAND,Blocks.WATER,Blocks.AIR),CELL));
        assertNull(DustRollGoal.dustFloor(site(Blocks.SAND,Blocks.AIR,Blocks.STONE),CELL));
    }

    @Test void validOffsetsRemainUsableAfterDriftButNotDisplacement() {
        var center=Vec3.atBottomCenterOf(CELL);
        double edge=LooseSpots.POINT_R+Spots.ARRIVED;
        assertTrue(DustRollGoal.atPatch(center.add(edge,0,-LooseSpots.POINT_R),CELL));
        assertFalse(DustRollGoal.atPatch(center.add(1,0,0),CELL));
        assertFalse(DustRollGoal.atPatch(center.add(0,-1,0),CELL));
    }
}
