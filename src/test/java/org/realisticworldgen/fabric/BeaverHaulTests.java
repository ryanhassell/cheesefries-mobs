package org.realisticworldgen.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.*;

@Isolated
class BeaverHaulTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static LevelAccessor log(boolean wet,boolean writable) {
        return (LevelAccessor)Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(),new Class<?>[]{LevelAccessor.class},
                (proxy,method,args)->switch(method.getName()) {
                    case "getFluidState"->(wet?Fluids.WATER:Fluids.EMPTY).defaultFluidState();
                    case "setBlock"->{
                        assertEquals(BlockPos.ZERO,args[0]);
                        assertEquals((wet?Blocks.WATER:Blocks.AIR).defaultBlockState(),args[1]);
                        yield writable;
                    }
                    default->throw new AssertionError(method);
                });
    }

    @Test void aDeniedWriteCannotGiveTheBeaverALog() {
        assertFalse(BeaverWorks.tryTake(log(false,false),BlockPos.ZERO));
        assertTrue(BeaverWorks.tryTake(log(false,true),BlockPos.ZERO));
        assertTrue(BeaverWorks.tryTake(log(true,true),BlockPos.ZERO));
    }

    @Test void disablingGriefingAtPickupLeavesTheLogInPlace() {
        var prior=BeaverPond.guard;
        try {
            BeaverPond.guard=new BeaverPond.Guard() {
                public boolean active(LevelReader level) {return false;}
                public boolean griefing(LevelReader level) {return false;}
                public long day(LevelReader level) {return 0;}
                public long inhabited(LevelReader level,BlockPos at) {return 0;}
            };
            assertFalse(BeaverWorks.tryTake(log(false,true),BlockPos.ZERO));
        } finally {
            BeaverPond.guard=prior;
        }
    }
}
