package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class TapirRestTests {
    private static final BlockPos BANK=new BlockPos(-16,70,15);
    private static final Vec3 FEET=Vec3.atBottomCenterOf(BANK);
    private final Map<BlockPos,Block> blocks=new HashMap<>();
    private final LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),
            new Class<?>[]{LevelReader.class},(proxy,method,args)->{
                var p=(BlockPos)args[0];
                var block=blocks.getOrDefault(p,p.getY()<BANK.getY()?Blocks.DIRT:Blocks.AIR);
                return switch(method.getName()) {
                    case "hasChunkAt" -> block!=null;
                    case "getBlockState" -> {
                        assertNotNull(block,"read beyond loaded bank");
                        yield block.defaultBlockState();
                    }
                    default -> throw new AssertionError(method);
                };
            });

    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void firstOverheadCoverMustBeLeafyAndWithinReach() {
        assertFalse(Tapir.restSpot(level,FEET,0));
        blocks.put(BANK.above(11),Blocks.JUNGLE_LEAVES);
        assertFalse(Tapir.restSpot(level,FEET,0));
        blocks.put(BANK.above(10),Blocks.JUNGLE_LEAVES);
        assertTrue(Tapir.restSpot(level,FEET,0));
        blocks.put(BANK.above(2),Blocks.OAK_PLANKS);
        assertFalse(Tapir.restSpot(level,FEET,0));
        blocks.put(BANK.above(2),Blocks.OAK_LEAVES);
        assertTrue(Tapir.restSpot(level,FEET,0));
        assertFalse(Tapir.restSpot(level,FEET.add(0,.5,0),0));
    }

    @Test void dryGroundRequiredFromRumpToSnoutAtChunkEdges() {
        for(var dir:Direction.Plane.HORIZONTAL) {
            blocks.clear();
            blocks.put(BANK.above(5),Blocks.OAK_LEAVES);
            blocks.put(BANK,Blocks.LEAF_LITTER);
            blocks.put(BANK.relative(dir),Blocks.FERN);
            float yaw=dir.toYRot();
            assertTrue(Tapir.restSpot(level,FEET,yaw));
            var nose=BANK.relative(dir,2);
            blocks.put(nose,null);
            assertFalse(Tapir.restSpot(level,FEET,yaw));
            assertTrue(Tapir.restSpot(level,FEET,yaw+180));
            blocks.put(nose,Blocks.WATER);
            assertFalse(Tapir.restSpot(level,FEET,yaw));
            blocks.put(nose,Blocks.AIR);
            blocks.put(nose.above(),Blocks.OAK_LOG);
            assertFalse(Tapir.restSpot(level,FEET,yaw));
            blocks.remove(nose.above());
            var back=BANK.relative(dir,-1).below();
            blocks.put(back,Blocks.AIR);
            assertFalse(Tapir.restSpot(level,FEET,yaw));
            blocks.put(back,Blocks.MAGMA_BLOCK);
            assertFalse(Tapir.restSpot(level,FEET,yaw));
            blocks.put(back,Blocks.GRASS_BLOCK);
            assertTrue(Tapir.restSpot(level,FEET,yaw));
            blocks.put(BANK,Blocks.WATER);
            assertFalse(Tapir.restSpot(level,FEET,yaw));
        }
    }
}
