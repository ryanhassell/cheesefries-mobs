package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BrookTroutCurrentPoseTests {
    private final BrookTroutModel model=new BrookTroutModel(BrookTroutModel.createBodyLayer().bakeRoot());
    private final BrookTroutRenderState state=new BrookTroutRenderState();

    private void pose(float hold,int tick) {
        state.ageInTicks=tick;
        BrookTroutRenderer.fill(state,0,.04F,0,hold,0,0,0,0,0,.41F);
        model.setupAnim(state);
    }

    @Test void bracingFansThePectoralsWithoutRisingOrDarting() {
        var front=model.root().getChild("front");
        var fins=front.getChild("pectoral");
        for(int t=0;t<40;t++) {
            pose(0,t);
            float swim=fins.xScale;
            pose(1,t);
            assertTrue(fins.xScale>swim+.05F);
            assertEquals(-.04F,front.xRot,.00001F);
            assertEquals(0F,state.leap);
            assertEquals(0F,state.dart);
        }
    }

    @Test void tailBeatContinuesDuringTheBrace() {
        var caudal=model.root().getChild("front").getChild("back").getChild("caudal");
        pose(1,0);
        float start=caudal.yRot;
        for(int t=1;t<=16;t++) pose(1,t);
        assertTrue(Math.abs(caudal.yRot-start)>.05F);
    }

    @Test void releasingTheBraceRestoresTheSwimRig() {
        var front=model.root().getChild("front");
        var fins=front.getChild("pectoral");
        pose(0,24);
        float swim=fins.xScale;
        pose(1,15);
        pose(0,24);
        assertEquals(swim,fins.xScale);
        assertEquals(0F,front.xRot,.00001F);
    }
}
