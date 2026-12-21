package org.realisticworldgen.fabric.fauna;

import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FlyingFoxRoostTests {
    private static final BlockPos ROOST=new BlockPos(15,70,-1);
    private static final Vec3 GRIP=Vec3.atBottomCenterOf(ROOST).add(0,.12,0);

    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static LevelReader crown(Block support) {
        return (LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),new Class<?>[]{LevelReader.class},
                (proxy,method,args)->switch(method.getName()) {
                    case "hasChunkAt" -> support!=null;
                    case "getBlockState" -> {
                        assertNotNull(support,"read past an unloaded edge");
                        assertEquals(ROOST.above(),args[0],"only the bat's own support is edible");
                        yield support.defaultBlockState();
                    }
                    default -> throw new AssertionError(method);
                });
    }

    @Test void theLastBiteStillNeedsFruit() {
        for(var b:new Block[]{Blocks.OAK_LEAVES,Blocks.DARK_OAK_LEAVES,Blocks.CHERRY_LEAVES})
            assertTrue(FlyingFox.feedingGrip(crown(b),ROOST,GRIP));
        for(var b:new Block[]{null,Blocks.AIR,Blocks.OAK_LOG,Blocks.BIRCH_LEAVES})
            assertFalse(FlyingFox.feedingGrip(crown(b),ROOST,GRIP));
    }

    @Test void aBatReturningToItsGripMustBeWithinOneHangingStep() {
        var oak=crown(Blocks.OAK_LEAVES);
        assertTrue(FlyingFox.feedingGrip(oak,ROOST,GRIP.add(.039,0,0)));
        assertFalse(FlyingFox.feedingGrip(oak,ROOST,GRIP.add(0,-.041,0)));
        assertFalse(FlyingFox.feedingGrip(oak,ROOST,GRIP.add(.03,0,.03)));
        assertFalse(FlyingFox.feedingGrip(oak,ROOST,GRIP.add(1,0,0)));
    }
}
