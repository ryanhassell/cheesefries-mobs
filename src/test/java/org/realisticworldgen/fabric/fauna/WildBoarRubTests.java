package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.*;

class WildBoarRubTests {
    private static final BlockPos TREE=new BlockPos(-16,64,15);

    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void theSameShoulderMeetsEveryFaceAtBothAdultWidths() {
        for(var side:Direction.Plane.HORIZONTAL) for(float scale:new float[]{1,WildBoar.SOW_SCALE}) {
            var site=new WildBoarRubGoal.Site(TREE,side);
            double yaw=Math.toRadians(site.forward().toYRot());
            assertEquals(-side.getStepX(),Math.cos(yaw),1e-6);
            assertEquals(-side.getStepZ(),Math.sin(yaw),1e-6);
            double width=WildBoar.WIDE*scale;
            assertTrue(site.gap(site.approach())>1);
            assertFalse(site.touching(site.approach(),width));
            var pressed=site.approach().relative(side,width/2-site.gap(site.approach()));
            assertTrue(site.touching(pressed,width));
            assertFalse(site.touching(pressed.relative(side,-.01),width),"inside bark");
            assertFalse(site.touching(pressed.relative(side,.04),width),"pushed away");
            assertFalse(site.touching(pressed.relative(site.forward(),.2),width),"past the trunk");
            assertFalse(site.touching(pressed.add(0,-.5,0),width),"on a lower ledge");
        }
    }

    private static LevelReader woods(BlockPos changed,Block block) {
        return (LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),new Class<?>[]{LevelReader.class},
                (proxy,method,args)->switch(method.getName()) {
                    case "hasChunkAt" -> block!=null||!changed.equals(args[0]);
                    case "getBlockState" -> {
                        var pos=(BlockPos)args[0];
                        if(pos.equals(changed)) {
                            assertNotNull(block,"unloaded neighbour read");
                            yield block.defaultBlockState();
                        }
                        yield (pos.getY()<TREE.getY()?Blocks.DIRT:Blocks.AIR).defaultBlockState();
                    }
                    default -> throw new AssertionError(method);
                });
    }

    @Test void aDryApproachLeavesTurningAndSnoutRoom() {
        var site=new WildBoarRubGoal.Site(TREE,Direction.EAST);
        for(int row=1;row<=2;row++) for(int n=-1;n<=1;n++) {
            var cell=TREE.east(row).relative(site.forward(),n);
            assertTrue(site.clear(woods(cell,Blocks.LEAF_LITTER)));
            assertFalse(site.clear(woods(cell,null)));
            for(var block:new Block[]{Blocks.STONE,Blocks.WATER,Blocks.LAVA,Blocks.SWEET_BERRY_BUSH})
                assertFalse(site.clear(woods(cell,block)));
            for(var floor:new Block[]{Blocks.AIR,Blocks.WATER,Blocks.MAGMA_BLOCK,Blocks.CAMPFIRE})
                assertFalse(site.clear(woods(cell.below(),floor)));
        }
    }
}
