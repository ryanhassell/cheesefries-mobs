package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.Whale;

import static org.junit.jupiter.api.Assertions.*;

class WhaleRigTests {
    @Test void bothLobesFollowTheSameHingeAndThePleatsFollowTheJaw() {
        var root=WhaleModel.createBodyLayer().bakeRoot();
        var model=new WhaleModel(root);
        var body=root.getChild("body");
        var head=body.getChild("head");
        var jaw=head.getChild("jaw");
        var pleats=jaw.getChild("pleats");
        var mid=body.getChild("mid");
        var stock=mid.getChild("stock");
        var peduncle=stock.getChild("peduncle");
        var flukes=peduncle.getChild("flukes");
        var wrist=body.getChild("pec_left").getChild("wrist");
        var s=new WhaleRenderState();
        float lift=0,flex=0,swollen=0;
        for(var work:Whale.Work.values()) {
            s.work=work;
            for(int tick=0;tick<161;tick++) {
                float p=tick/160F;
                s.phase=p;s.ageInTicks=tick;s.stroke=tick*.082F;s.effort=.85F;
                s.turn=(float)Math.sin(tick*.06);
                s.up=work==Whale.Work.BLOW?1:0;
                s.roll=work==Whale.Work.ROLL?1:0;
                s.lunging=work==Whale.Work.LUNGE?Math.clamp(Math.min(p,1-p)*5,0,1):0;
                s.gulp=work==Whale.Work.LUNGE?Math.clamp((p-.5F)*10,0,1):0;
                model.setupAnim(s);
                assertEquals(6.05F,pleats.y,.001F);
                assertEquals(0,pleats.xRot,.001F);
                assertEquals(1,pleats.zScale,.001F);
                if(s.lunging==0) assertTrue(jaw.xRot<.02F);
                assertTrue(head.getChild("ridge").y>=-15);
                assertTrue(flukes.z>0&&flukes.z<48*peduncle.getChild("tip").zScale-6);
                float delta=flukes.getChild("fluke_left").xRot-flukes.getChild("fluke_right").xRot;
                assertTrue(Math.abs(delta)<.1F);
                if(work==Whale.Work.SOUND)lift=Math.max(lift,flukes.xRot);
                flex=Math.max(flex,Math.abs(wrist.zRot));
                swollen=Math.max(swollen,jaw.yScale);
                root.visit(new PoseStack(),(pose,path,idx,cube)->assertTrue(pose.pose().isFinite(),path));
            }
        }
        assertTrue(lift>.5F);
        assertTrue(flex>.2F);
        assertTrue(swollen>1.4F);
    }
}
