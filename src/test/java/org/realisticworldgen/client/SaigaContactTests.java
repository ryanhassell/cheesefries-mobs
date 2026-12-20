package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.SaigaRenderState.Pose;

import static org.junit.jupiter.api.Assertions.*;

class SaigaContactTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static SaigaModel model(boolean lamb) {
        return new SaigaModel((lamb?SaigaModel.createLambLayer():SaigaModel.createBodyLayer()).bakeRoot());
    }

    private static float clearance(PoseStack.Pose pose,ModelPart.Cube cube) {
        float bottom=Float.NEGATIVE_INFINITY;
        for(var face:cube.polygons) for(var v:face.vertices()) {
            var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ()));
            bottom=Math.max(bottom,p.y*16F);
        }
        return 24F-bottom;
    }

    @Test void noseCropsTheTurfWithoutBurrowingOrDetaching() {
        for(boolean lamb:new boolean[]{false,true}) {
            var model=model(lamb);
            var s=new SaigaRenderState();
            s.isBaby=lamb;
            s.pose=Pose.GRAZE;
            float[] range={100,-100};
            for(int i=0;i<32;i++) {
                s.ageInTicks=i*6.5F;
                s.individual=i%4*.25F;
                s.male=!lamb&&i%2==0;
                model.setupAnim(s);
                model.root().visit(new PoseStack(),(pose,path,index,cube)->{
                    float gap=clearance(pose,cube);
                    if(path.endsWith("/nose")) {
                        range[0]=Math.min(gap,range[0]);
                        range[1]=Math.max(gap,range[1]);
                    }
                });
                var neck=model.root().getChild("neck");
                var stack=new PoseStack();
                neck.translateAndRotate(stack);
                assertInside(model.root().getChild("body"),stack.last().pose().transformPosition(new Vector3f()));
                var tip=new Vector3f(0,0,(lamb?-3F:-4F)/16F);
                assertInside(model.root().getChild("head"),stack.last().pose().transformPosition(tip));
            }
            assertTrue(range[0]>=0&&range[0]<.08F,"closest nose gap "+range[0]+" lamb="+lamb);
            assertTrue(range[1]<.26F&&range[1]-range[0]>.08F,"grazing motion "+range[0]+" to "+range[1]);
        }
    }

    private static void assertInside(ModelPart part,Vector3f joint) {
        part.visit(new PoseStack(),(pose,path,index,cube)->{
            if(!path.isEmpty()) return;
            var p=new Matrix4f(pose.pose()).invert().transformPosition(joint).mul(16F);
            assertTrue(p.x>cube.minX&&p.x<cube.maxX&&p.y>cube.minY&&p.y<cube.maxY&&p.z>cube.minZ&&p.z<cube.maxZ,
                    "neck joint "+p);
        });
    }

    @Test void hoovesFollowTheFloorWhenShiftingWeightAndFolding() {
        for(boolean lamb:new boolean[]{false,true}) {
            var model=model(lamb);
            var s=new SaigaRenderState();
            s.isBaby=lamb;
            for(var pose:new Pose[]{Pose.SLEEP,Pose.GRAZE}) for(float phase:new float[]{.25F,.5F,.75F,1F}) {
                s.pose=pose;
                s.individual=phase;
                model.setupAnim(s);
                model.root().visit(new PoseStack(),(matrix,path,index,cube)->{
                    if(path.startsWith("/leg_")) assertEquals(0,clearance(matrix,cube),.001F,path);
                });
            }
        }
    }

    @Test void sleepingBellyStaysPlantedThroughBreathing() {
        for(boolean lamb:new boolean[]{false,true}) {
            var model=model(lamb);
            var s=new SaigaRenderState();
            s.isBaby=lamb;
            s.pose=Pose.SLEEP;
            for(float phase:new float[]{.25F,.5F,.75F,1F}) {
                s.individual=phase;
                model.setupAnim(s);
                assertEquals(.012F*Math.sin(phase*Math.PI*2),model.root().getChild("body").xRot,.0001F);
                model.root().getChild("body").visit(new PoseStack(),(pose,path,index,cube)->
                        assertEquals(0,clearance(pose,cube),.001F));
            }
        }
    }
}
