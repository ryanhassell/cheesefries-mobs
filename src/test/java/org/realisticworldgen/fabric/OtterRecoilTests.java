package org.realisticworldgen.fabric;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.MobBehaviour.Doing;

import static org.junit.jupiter.api.Assertions.*;

class OtterRecoilTests {
    @BeforeAll static void setup() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void aPinchOutlivesTheChaseButNeverTheNextActivity() {
        assertFalse(RiverOtter.recoiling(Long.MIN_VALUE,0,Doing.CHASE));
        assertFalse(RiverOtter.recoiling(700,699,Doing.CHASE));
        assertTrue(RiverOtter.recoiling(700,700,Doing.CHASE));
        assertTrue(RiverOtter.recoiling(700,709,Doing.IDLE));
        assertFalse(RiverOtter.recoiling(700,710,Doing.IDLE));
        for(var doing:Doing.values()) if(doing!=Doing.CHASE&&doing!=Doing.IDLE)
            assertFalse(RiverOtter.recoiling(700,703,doing));
    }
}
