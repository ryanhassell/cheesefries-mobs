package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class KangarooPouchPoseTests {
    private final KangarooRenderer.Model rig=new KangarooRenderer.Model(KangarooRenderer.Model.layer().bakeRoot());
    private final KangarooRenderer.State s=new KangarooRenderer.State();

    private float nose(float amount) {
        s.pouchNod=amount;
        rig.setupAnim(s);
        var pose=new PoseStack();
        rig.body.translateAndRotate(pose);
        rig.chest.translateAndRotate(pose);
        rig.head.translateAndRotate(pose);
        rig.muzzle.translateAndRotate(pose);
        var tip=new Vector3f(0,0,-3.5F/16);
        return pose.last().pose().transformPosition(tip).y*16;
    }

    @Test void carrierLooksDownWithoutMovingThePouchOrFeet() {
        s.blue=s.carry=s.grounded=true;
        s.yRot=20;
        for(int i=0;i<32;i++) {
            s.ageInTicks=i;
            float y=nose(0),foot=rig.foot_l.xRot,chest=rig.chest.xRot;
            assertTrue(nose(1)>y+3);
            assertEquals(0,rig.head.yRot,1e-5);
            assertEquals(foot,rig.foot_l.xRot);
            assertEquals(chest,rig.chest.xRot);
            assertEquals(y,nose(0),1e-5);
        }
    }

    @Test void theReplyRaisesOnlyTheExposedHead() {
        s.isBaby=s.pouched=true;
        float y=nose(0);
        assertTrue(nose(1)<y-2);
        assertTrue(rig.body.skipDraw&&rig.chest.skipDraw&&rig.head.visible);
        assertFalse(rig.arm_l.visible||rig.tail.visible||rig.thigh_r.visible);
        s.isBaby=s.pouched=false;
        assertEquals(nose(0),nose(1),1e-5);
        assertTrue(rig.arm_l.visible&&rig.tail.visible&&rig.thigh_r.visible);
    }

    @Test void staleGlancesDoNotChangeFlightOrAnEmptyPouch() {
        s.grounded=true;
        assertEquals(nose(0),nose(1),1e-5);
        s.carry=s.fast=true;
        assertEquals(nose(0),nose(1),1e-5);
        s.fast=s.grounded=false;
        s.hop=1;
        assertEquals(nose(0),nose(1),1e-5);
    }
}
