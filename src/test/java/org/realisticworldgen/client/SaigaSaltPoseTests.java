package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Saiga;

import static org.junit.jupiter.api.Assertions.*;

class SaigaSaltPoseTests {
    @Test void theNoseReachesSaltAndLiftsWithoutTheHoovesLeavingTheGround() {
        var state=new SaigaRenderState();
        state.pose=SaigaRenderState.Pose.valueOf(Saiga.Work.LICK.name());
        var model=new SaigaModel(SaigaModel.createBodyLayer().bakeRoot());
        var stack=new PoseStack();
        var point=new Vector3f();
        for(int n=0;n<=3;n++) {
            state.saltLayers=n;
            float top=n*.125F,edge=.37F+.1F*Math.max(0,n-1);
            float closest=1,highest=0;
            for(int t=0;t<72;t++)for(float amount:new float[]{.1F,.4F,.75F,1}) {
                state.ageInTicks=t*.5F;
                state.male=t%2==0;
                state.lick=amount;
                model.setupAnim(state);
                int[] legs={0};
                float[] gap={1};
                model.root().visit(stack,(matrix,path,i,cube)->{
                    float low=1;
                    for(var poly:cube.polygons)for(var vertex:poly.vertices()) {
                        matrix.pose().transformPosition(vertex.worldX(),vertex.worldY(),vertex.worldZ(),point);
                        float h=1.5F-point.y;
                        low=Math.min(low,h);
                        assertTrue(h>=-1e-5F);
                        if(path.endsWith("/nose")) {
                            assertTrue(h>=top);
                            if(-point.z>edge)gap[0]=Math.min(gap[0],h-top);
                        }
                    }
                    if(path.startsWith("/leg_")) {
                        legs[0]++;
                        assertEquals(0,low,1e-5F);
                    }
                });
                assertEquals(4,legs[0]);
                if(amount==1) {
                    closest=Math.min(closest,gap[0]);
                    highest=Math.max(highest,gap[0]);
                }
            }
            assertTrue(closest<.008F);
            assertTrue(highest>.03F&&highest<.06F);
        }
    }

    @Test void saltBlendCannotOverrideLambOrBoltPose() {
        for(boolean lamb:new boolean[]{true,false}) {
            var model=new SaigaModel((lamb?SaigaModel.createLambLayer():SaigaModel.createBodyLayer()).bakeRoot());
            var state=new SaigaRenderState();
            state.isBaby=lamb;
            state.pose=lamb?SaigaRenderState.Pose.IDLE:SaigaRenderState.Pose.BOLT;
            state.walkAnimationSpeed=.8F;
            model.setupAnim(state);
            var head=model.root().getChild("head");
            var before=head.storePose();
            state.lick=1;
            model.setupAnim(state);
            assertEquals(before,head.storePose());
        }
    }
}
