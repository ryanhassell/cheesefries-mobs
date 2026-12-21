package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SableLarderPoseTests {
    private final ModelPart root=SableModel.createBodyLayer().bakeRoot();
    private final SableModel model=new SableModel(root);
    private final ModelPart body=root.getChild("body"),head=body.getChild("head"),nose=head.getChild("snout");

    private Vector3f tip(SableRenderState state) {
        model.setupAnim(state);
        var pose=new PoseStack();
        body.translateAndRotate(pose);
        head.translateAndRotate(pose);
        nose.translateAndRotate(pose);
        return pose.last().pose().transformPosition(0,0,-2F/16,new Vector3f()).mul(16);
    }

    @Test void uprightNoseTracksOpeningAndSniffsTwiceWithoutMovingPaws() {
        var s=new SableRenderState();
        s.stand=1;
        for(int pitch:new int[]{-40,-12,8}) {
            s.xRot=pitch;
            int peaks=0;
            boolean lifting=false;
            Vector3f last=null;
            for(int i=0;i<=100;i++) {
                s.phase=i/100F;
                s.ageInTicks=i*.6F;
                s.scent=0;
                tip(s);
                float[] paws=new float[4];
                for(int j=0;j<4;j++) paws[j]=body.getChild("leg"+j).xRot;
                s.scent=1;
                var p=tip(s);
                if(i==0) assertEquals(Math.toRadians(pitch),body.xRot+head.xRot,1e-5);
                assertEquals(0,head.yRot,1e-5);
                for(int j=0;j<4;j++) assertEquals(paws[j],body.getChild("leg"+j).xRot);
                if(last!=null) {
                    if(lifting&&p.y>last.y) peaks++;
                    lifting=p.y<last.y;
                    assertTrue(p.distance(last)<.2F);
                }
                last=p;
            }
            assertEquals(2,peaks);
        }
    }

    @Test void ordinaryStandAndOtherActionsAreUnaffectedByStaleScent() {
        for(int i=0;i<7;i++) {
            var s=new SableRenderState();
            s.phase=.46F;s.stand=1;
            switch(i) {
                case 0->s.kit=true;
                case 1->s.stand=0;
                case 2->s.climb=1;
                case 3->s.curl=1;
                case 4->s.tailPuff=1;
                case 5->s.chase=1;
                case 6->s.eat=1;
            }
            var normal=tip(s);
            s.scent=1;
            assertEquals(0,tip(s).distance(normal),1e-5);
        }
    }
}
