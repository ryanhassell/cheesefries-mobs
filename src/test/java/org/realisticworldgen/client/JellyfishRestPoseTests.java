package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class JellyfishRestPoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static class Bounds {
        float left=1,right=-1,top=2,bottom,bellTop=2,radius;

        Bounds(ModelPart root) {
            root.visit(new PoseStack(),(matrix,path,index,cube)->{
                for(var face:cube.polygons)for(var v:face.vertices()) {
                    var p=matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                    left=Math.min(left,p.x);
                    right=Math.max(right,p.x);
                    top=Math.min(top,p.y);
                    if(!path.contains("mound"))bellTop=Math.min(bellTop,p.y);
                    bottom=Math.max(bottom,p.y);
                    radius=Math.max(radius,(float)Math.hypot(p.x,p.z));
                }
            });
            assertTrue(bottom<=1.50001F,"bell clipped the bed");
            assertTrue(radius<.38F,"outside the landing space");
        }
    }

    @Test void dimRosetteFoldsAndKeepsPulsingClearOfTheBed() {
        var root=UpsideDownJellyfishModel.createBodyLayer().bakeRoot();
        var model=new UpsideDownJellyfishModel(root);
        var state=new UpsideDownJellyfishRenderState();
        var bell=root.getChild("bell");
        var flap=bell.getChild("flap0");
        var tip=bell.getChild("mound").getChild("arm0").getChild("tip");
        for(int k=0;k<256;k++) {
            state.pulse=(k%64)/64F;
            state.ageInTicks=40+k*1.3F;
            state.individual=k*.236F%1;
            float open=0,angle=0;
            for(float fold:new float[]{0,.25F,.5F,.75F,1}) {
                state.rest=fold;
                model.setupAnim(state);
                var size=new Bounds(root);
                if(fold==0) {
                    open=1.5F-size.top;
                    angle=tip.xRot;
                } else if(fold==1) {
                    assertTrue(1.5F-size.top<open*.5F);
                    assertTrue(size.right-size.left>=3*(1.5F-size.top),"low resting profile");
                    assertTrue(size.bellTop-size.top<=size.bottom-size.bellTop,"frills above the rim");
                    assertTrue(tip.xRot>angle+.45F);
                    if(k%64==0)assertTrue(flap.xRot<.30F);
                    if(k%64==16)assertTrue(flap.xRot>.65F);
                }
            }
        }
    }

    @Test void disturbedBellClearsItsLandingAsTheFrillsUnfold() {
        var root=UpsideDownJellyfishModel.createBodyLayer().bakeRoot();
        var model=new UpsideDownJellyfishModel(root);
        var state=new UpsideDownJellyfishRenderState();
        for(int k=0;k<32;k++)for(int tick=0;tick<=8;tick++) {
            state.flight=.06F*tick;
            state.rest=1-tick/8F;
            state.ageInTicks=k*13+tick;
            state.pulse=k/32F+tick/12F;
            model.setupAnim(state);
            new Bounds(root);
        }
    }

    @Test void fullFlightOverridesAnyRemainingFoldAndReusedModelOpensAgain() {
        var root=UpsideDownJellyfishModel.createBodyLayer().bakeRoot();
        var model=new UpsideDownJellyfishModel(root);
        var state=new UpsideDownJellyfishRenderState();
        var mound=root.getChild("bell").getChild("mound");
        var tip=mound.getChild("arm0").getChild("tip");
        state.flight=1;
        state.pulse=.25F;
        model.setupAnim(state);
        float angle=tip.xRot;
        state.rest=1;
        state.flight=0;
        model.setupAnim(state);
        assertTrue(mound.yScale<1);
        state.flight=1;
        model.setupAnim(state);
        assertEquals(1,mound.yScale);
        assertEquals(angle,tip.xRot);
        state.rest=state.flight=0;
        model.setupAnim(state);
        assertEquals(1,mound.yScale);
    }
}
