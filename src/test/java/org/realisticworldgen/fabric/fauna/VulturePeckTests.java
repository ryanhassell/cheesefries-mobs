package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VulturePeckTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void sameRockAndCloseEnoughToReach() {
        var stone=new BlockPos(-16,69,15);
        var feet=Vec3.atBottomCenterOf(stone.above());
        assertTrue(Vulture.withinBeak(feet,feet,stone));
        assertTrue(Vulture.withinBeak(feet,feet.add(.29,0,0),stone));
        assertFalse(Vulture.withinBeak(feet,feet.add(.31,0,0),stone));
        assertFalse(Vulture.withinBeak(feet,feet.add(0,.1,0),stone));
        assertFalse(Vulture.withinBeak(feet.add(0,-.01,0),feet,stone));
        assertFalse(Vulture.withinBeak(feet.add(.49,0,0),feet.add(.51,0,0),stone));
        assertFalse(Vulture.withinBeak(feet.add(-.51,0,0),feet.add(-.49,0,0),stone));
        assertFalse(Vulture.withinBeak(feet,feet,stone.above()));
    }
}
