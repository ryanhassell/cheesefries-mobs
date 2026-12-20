package org.realisticworldgen.client;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HedgehogShoulderRenderTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void perchedFeetStayTuckedAndGroundCurlReturns() {
        var root=HedgehogModel.createBodyLayer().bakeRoot();
        var body=root.getChild("r").getChild("body");
        var model=new HedgehogModel(root);
        var state=new HedgehogRenderState();
        state.onShoulder=true;
        state.walkAnimationSpeed=1;
        state.walkAnimationPos=5;
        HedgehogRenderer.fill(state,1,1,.25F);
        model.setupAnim(state);
        assertEquals(0F,state.walkAnimationSpeed);
        assertEquals(0F,state.walkAnimationPos);
        assertEquals(0F,state.snout);
        assertTrue(body.getChild("leg0").xRot>0&&body.getChild("leg2").xRot<0);
        float nose=body.getChild("head").z;
        float height=body.y;
        state.ageInTicks=12;
        model.setupAnim(state);
        assertNotEquals(height,body.y,"breathing continues while perched");

        state.onShoulder=false;
        state.walkAnimationSpeed=.6F;
        HedgehogRenderer.fill(state,1,0,.25F);
        model.setupAnim(state);
        assertEquals(.6F,state.walkAnimationSpeed);
        assertTrue(body.getChild("head").z>nose+4,"nose tucks back into a ground curl");
    }
}
