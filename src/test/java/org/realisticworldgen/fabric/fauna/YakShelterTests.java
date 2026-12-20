package org.realisticworldgen.fabric.fauna;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class YakShelterTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void bothFlanksFaceInwardAroundTheCompass() {
        for(int yaw=-180;yaw<180;yaw+=15)for(int side:new int[]{-1,1}) {
            var angle=Math.toRadians(yaw);
            var offset=new Vec3(Math.cos(angle),0,Math.sin(angle)).scale(side*1.5);
            for(int turn:new int[]{-30,0,30}) {
                var flank=Yak.Flank.beside(offset,Mth.wrapDegrees(yaw+turn));
                assertNotNull(flank);
                assertEquals(0,Mth.wrapDegrees(flank.yaw()-yaw),.01);
                assertEquals(side,flank.action(false).shelterSide());
                assertEquals(-side,flank.action(true).shelterSide());
            }
        }
    }

    @Test void onlyLevelSideBySidePairsWithinTheTurnLimit() {
        assertNotNull(Yak.Flank.beside(new Vec3(1.35,.125,0),0));
        assertNotNull(Yak.Flank.beside(new Vec3(-1.85,-.125,0),0));
        for(var p:new Vec3[]{new Vec3(1.34,0,0),new Vec3(1.86,0,0),new Vec3(1.55,.25,0),
                new Vec3(-1.55,-.25,0),new Vec3(0,0,-1.55),new Vec3(0,0,1.55)})
            assertNull(Yak.Flank.beside(p,0));
        assertNull(Yak.Flank.beside(new Vec3(1.55,0,0),36));
        for(var act:new Yak.Action[]{Yak.Action.IDLE,Yak.Action.GRAZE,Yak.Action.HUDDLE,Yak.Action.SLEEP,Yak.Action.SHAKE})
            assertEquals(0,act.shelterSide());
    }

    @Test void onlyDriftsAtOrBelowTheHoovesAreClear() {
        for(int layers=1;layers<=8;layers++) {
            double feet=(layers-1)*.125;
            assertTrue(Yak.snowClears(layers,feet));
            assertTrue(Yak.snowClears(layers,feet+.125));
            assertFalse(Yak.snowClears(layers,feet-.125));
        }
    }
}
