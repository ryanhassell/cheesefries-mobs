package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.client.RedDeerRenderState.State.*;

class RedDeerCalfCoverPoseTests {
    @Test void foldedThighsAndHoovesRemainOnTheFloorThroughoutTheTransition() {
        var root=RedDeerModel.createCalfLayer().bakeRoot();
        var model=new RedDeerModel(root);
        var s=new RedDeerRenderState();
        s.baby=s.isBaby=true;
        s.weight=new float[values().length];
        var p=new Vector3f();
        for(int i=0;i<=100;i++) {
            s.ageInTicks=i;
            s.weight[LIE.ordinal()]=i/100F;
            s.weight[IDLE.ordinal()]=1-s.weight[LIE.ordinal()];
            model.setupAnim(s);
            var low=new float[4];
            root.visit(new PoseStack(),(pose,path,index,cube)->{
                int leg=path.startsWith("/leg_fl")?0:path.startsWith("/leg_fr")?1:
                        path.startsWith("/hind_thigh_l")?2:path.startsWith("/hind_thigh_r")?3:-1;
                for(var face:cube.polygons) for(var v:face.vertices()) {
                    pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),p).mul(16);
                    assertTrue(p.y<=24.02F,path);
                    if(leg>=0) low[leg]=Math.max(low[leg],p.y);
                }
            });
            for(float y:low) assertEquals(24,y,.06F);
        }
    }

    @Test void lyingCalfKeepsStillButBreathesAndCanRiseAgain() {
        var root=RedDeerModel.createCalfLayer().bakeRoot();
        var model=new RedDeerModel(root);
        var s=new RedDeerRenderState();
        s.baby=s.isBaby=true;
        var body=root.getChild("body");
        var head=body.getChild("neck").getChild("head");
        s.state=IDLE;
        model.setupAnim(s);
        float standing=body.y;
        s.state=LIE;
        model.setupAnim(s);
        float breath=body.yScale;
        boolean moved=false;
        for(int i=1;i<=120;i++) {
            s.ageInTicks=i;
            model.setupAnim(s);
            assertTrue(body.y>standing+4);
            assertEquals(0,head.yRot,1e-5F);
            moved|=Math.abs(body.yScale-breath)>.001F;
        }
        assertTrue(moved);
        s.state=ALERT;
        model.setupAnim(s);
        assertEquals(standing,body.y,.01F);
    }
}
