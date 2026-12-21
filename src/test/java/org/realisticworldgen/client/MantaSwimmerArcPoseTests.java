package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.MantaRay;
import org.realisticworldgen.fabric.fauna.MantaRay.State;
import static org.junit.jupiter.api.Assertions.*;

class MantaSwimmerArcPoseTests {
    @Test void theInsideWingDropsAndTheHeadLeadsOnBothRigs() {
        for(boolean pup:new boolean[]{false,true}) for(float seed:new float[]{.1F,.9F}) {
            var root=(pup?MantaRayModel.createPupLayer():MantaRayModel.createBodyLayer()).bakeRoot();
            var model=new MantaRayModel(root);
            var core=root.getChild("core");
            var tail=core.getChild("tail");
            var s=new MantaRayRenderState();
            s.pup=s.isBaby=pup;
            s.individual=seed;
            s.state=State.CRUISE;
            model.setupAnim(s);
            float straight=tail.yRot;
            s.state=State.CIRCLE;
            model.setupAnim(s);
            int side=MantaRay.circleTurn(seed);
            assertEquals(-side*.4F,core.zRot,.0001F);
            assertTrue(side*core.yRot>.08F);
            assertTrue(side*(tail.yRot-straight)<-.2F);
        }
    }

    @Test void aRetreatEasesOutOfTheTurnWithoutHoldingThePose() {
        var root=MantaRayModel.createBodyLayer().bakeRoot();
        var model=new MantaRayModel(root);
        var core=root.getChild("core");
        var s=new MantaRayRenderState();
        s.state=State.FLEE;
        s.pose=MantaRayModel.target(State.CIRCLE);
        float prior=.4F;
        for(int i=0;i<36;i++) {
            MantaRayRenderer.ease(s.pose,MantaRayModel.target(s.state),1);
            model.setupAnim(s);
            assertTrue(core.zRot<prior&&prior-core.zRot<.07F);
            assertEquals(-.225F*core.zRot,core.yRot,.0001F);
            prior=core.zRot;
        }
        assertTrue(prior<.001F);
    }
}
