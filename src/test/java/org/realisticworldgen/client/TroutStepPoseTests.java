package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TroutStepPoseTests {
    @Test void airborneLeapKeepsItsArchInsteadOfRollingOntoTheBank() {
        var model=new BrookTroutModel(BrookTroutModel.createBodyLayer().bakeRoot());
        var front=model.root().getChild("front");
        var state=new BrookTroutRenderState();
        for(float amount:new float[]{.01F,.25F,1F}) for(float climb:new float[]{.25F,-.25F}) {
            float slope=BrookTroutRenderer.climb(64+climb,64);
            assertEquals(climb,slope);
            BrookTroutRenderer.fill(state,0,.2F,0,0,amount,0,0,0,slope,.5F);
            var stack=new PoseStack();
            BrookTroutRenderer.applyFlop(state,stack,1);
            assertEquals(new Matrix4f(),stack.last().pose());
            model.setupAnim(state);
            assertTrue(front.xRot*climb<0);
            assertEquals(.42F*amount,front.getChild("back").xRot,.00001F);
        }
        state.leap=0;
        var stranded=new PoseStack();
        BrookTroutRenderer.applyFlop(state,stranded,1);
        assertNotEquals(new Matrix4f(),stranded.last().pose());
        state.isInWater=true;
        var swimming=new PoseStack();
        BrookTroutRenderer.applyFlop(state,swimming,1);
        assertEquals(new Matrix4f(),swimming.last().pose());
    }
}
