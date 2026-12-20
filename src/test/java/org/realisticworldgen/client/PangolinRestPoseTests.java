package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PangolinRestPoseTests {
    private final PangolinModel model=new PangolinModel(PangolinModel.createBodyLayer().bakeRoot());
    private final PangolinRenderState state=new PangolinRenderState();

    @Test void allFourFeetStayPlantedAndTheChinClearsTheTunnelFloor() {
        var stack=new PoseStack();
        var v=new Vector3f();
        state.sleep=1;
        float lowest=1,highest=0;
        for(int t=0;t<120;t+=3) {
            state.ageInTicks=t;
            state.individual=t%7/7F;
            model.setupAnim(state);
            int[] feet={0};
            float[] chin={1};
            model.root().visit(stack,(pose,path,index,cube)->{
                float low=1;
                for(var face:cube.polygons) for(var vertex:face.vertices()) {
                    pose.pose().transformPosition(vertex.worldX(),vertex.worldY(),vertex.worldZ(),v);
                    float height=1.5F-v.y;
                    low=Math.min(low,height);
                    assertTrue(height>=-1e-5F&&height<.85F);
                    assertTrue(Math.abs(v.x)<.45F&&Math.abs(v.z)<1.4F);
                }
                if(path.endsWith("/foot")) {
                    assertEquals(0,low,1e-5F);
                    feet[0]++;
                }
                if(path.endsWith("/snout")) chin[0]=low;
            });
            assertEquals(4,feet[0]);
            assertTrue(chin[0]>.005F&&chin[0]<.02F);
            float back=model.root().getChild("body").y;
            lowest=Math.min(lowest,back);
            highest=Math.max(highest,back);
        }
        assertTrue(highest-lowest>.18F);
    }

    @Test void alarmDefenceDiggingAndWalkingTakePrecedenceDuringWakeUp() {
        state.ageInTicks=34;
        var body=model.root().getChild("body");
        state.sleep=1;
        model.setupAnim(state);
        assertTrue(body.y>19.8F);
        for(int i=0;i<4;i++) {
            state.alarm=i==0?1:0;
            state.curled=i==1?1:0;
            state.work=i==2?1:0;
            state.walkAnimationSpeed=i==3?1:0;
            state.sleep=0;
            model.setupAnim(state);
            var normal=body.storePose();
            var neck=body.getChild("chest").getChild("neck").storePose();
            state.sleep=1;
            model.setupAnim(state);
            assertEquals(normal,body.storePose());
            assertEquals(neck,body.getChild("chest").getChild("neck").storePose());
        }
    }
}
