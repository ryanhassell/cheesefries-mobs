package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HermitCrabAlarmPoseTests {
    @Test void theDoorClosesOverTheFaceAndReopensWithoutLosingTheShell() {
        var root=HermitCrabModel.createBodyLayer().bakeRoot();
        var model=new HermitCrabModel(root);
        var crab=root.getChild("crab");
        var claw=crab.getChild("arm_big");
        var shell=root.getChild("shell");
        var s=new HermitCrabRenderState();
        for(float size:new float[]{0,.5F,1}) {
            s.shell=size;
            s.hide=0;
            s.ageInTicks=0;
            model.setupAnim(s);
            float start=crab.z,open=claw.yRot,scale=shell.xScale;
            for(int t=1;t<=24;t++) {
                s.ageInTicks=t;
                s.hide=Math.clamp(s.hide+(t<=12?.09F:-.09F),0,1);
                model.setupAnim(s);
                assertTrue(shell.visible);
                assertEquals(scale,shell.xScale);
                if(t==12) {
                    assertFalse(crab.getChild("antenna_left").visible||crab.getChild("antenna_right").visible);
                    assertTrue(crab.z>start+3&&claw.yRot>open+1);
                }
            }
            assertTrue(crab.getChild("antenna_left").visible&&crab.getChild("antenna_right").visible);
            assertEquals(start,crab.z,.001F);
            assertEquals(open,claw.yRot,.23F);
        }
    }
}
