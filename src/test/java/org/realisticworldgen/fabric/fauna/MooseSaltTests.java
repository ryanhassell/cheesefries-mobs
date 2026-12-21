package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.Spots;

import static org.junit.jupiter.api.Assertions.*;

class MooseSaltTests {
    @BeforeAll static void init() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final Map<BlockPos,BlockState> blocks=new HashMap<>();
    private final BlockPos cell=new BlockPos(16,64,-16);
    private BlockPos missing;
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->{
                var p=(BlockPos)args[0];
                return switch(method.getName()) {
                    case "hasChunkAt"->!p.equals(missing);
                    case "getBlockState"->{
                        assertNotEquals(missing,p,"unloaded read");
                        yield blocks.getOrDefault(p,(p.getY()<64?Blocks.DIRT:Blocks.AIR).defaultBlockState());
                    }
                    default->throw new AssertionError(method);
                };
            });
    // Vanilla stand-ins supply the same full rock and layered shapes to the shared salt planner.
    private final SaigaRoute.Sites ground=new SaigaRoute.Sites(level,Blocks.CALCITE,Blocks.SNOW);

    @Test void standsBackFromEachOpenEdgeAndRequiresRackAndHoofRoom() {
        var claims=new Spots.Claims();
        for(var side:Direction.Plane.HORIZONTAL)for(int layers=0;layers<=3;layers++) {
            blocks.clear();
            missing=null;
            var salt=layers==0?cell.below():cell;
            blocks.put(salt,layers==0?Blocks.CALCITE.defaultBlockState()
                    :Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS,layers));
            var center=Vec3.atBottomCenterOf(cell);
            var site=MooseSaltGoal.stance(ground.plan(salt,center.relative(side,2),claims,new UUID(1,2),0));
            assertEquals(cell.relative(side),site.feet());
            assertEquals(1.43,site.stand().distanceTo(center),1e-6);
            assertTrue(ground.valid(site)&&MooseSaltGoal.clear(ground,site));
            var rack=cell.relative(side.getClockWise()).above(2);
            blocks.put(rack,Blocks.STONE.defaultBlockState());
            assertFalse(MooseSaltGoal.clear(ground,site));
            blocks.remove(rack);
            var heel=cell.relative(side,2).below();
            for(var hazard:new net.minecraft.world.level.block.Block[]{Blocks.MAGMA_BLOCK,Blocks.AIR,Blocks.LAVA}) {
                blocks.put(heel,hazard.defaultBlockState());
                assertFalse(MooseSaltGoal.clear(ground,site));
            }
            blocks.remove(heel);
            missing=cell.relative(side,2);
            assertFalse(MooseSaltGoal.clear(ground,site));
        }
    }

    @Test void noLickOnPlainRockWetOrTallSaltOrMissingRegistryKeys() {
        var from=Vec3.atBottomCenterOf(cell.west());
        var claims=new Spots.Claims();
        var who=new UUID(2,3);
        blocks.put(cell.below(),Blocks.STONE.defaultBlockState());
        assertNull(ground.plan(cell.below(),from,claims,who,0));
        blocks.put(cell,Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS,4));
        assertNull(ground.plan(cell,from,claims,who,0));
        blocks.put(cell,Blocks.WATER.defaultBlockState());
        assertNull(new SaigaRoute.Sites(level,null,Blocks.WATER).plan(cell,from,claims,who,0));
        blocks.put(cell.below(),Blocks.CALCITE.defaultBlockState());
        assertNull(ground.plan(cell.below(),from,claims,who,0));
        blocks.remove(cell);
        assertNull(new SaigaRoute.Sites(level,null,null).plan(cell.below(),from,claims,who,0));
    }
}
