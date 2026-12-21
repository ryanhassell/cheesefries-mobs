package org.realisticworldgen.fabric.fauna;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CanaryReplyTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void briefLiftAndSlowerRecoveryCannotReplayAfterTheWindow() {
        float previous=0;
        for(int left=15;left>=0;left--) {
            float pose=Canary.replyPose(left);
            assertTrue(pose>=0&&pose<=1);
            assertTrue(Math.abs(pose-previous)<=.251F);
            if(left>=11) assertTrue(pose>=previous);
            if(left<=5) assertTrue(pose<=previous);
            if(left>=5&&left<=11) assertEquals(1F,pose);
            previous=pose;
        }
        assertEquals(0F,previous);
        assertEquals(0F,Canary.replyPose(-200));
        assertEquals(0F,Canary.replyPose(200));
    }
}
