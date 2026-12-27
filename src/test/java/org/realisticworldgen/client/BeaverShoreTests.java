package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BeaverShoreTests {
    @Test void shoreCrossingFollowsTheInterpolatedStrokeOnBothSidesOfTheTick() {
        var model=new BeaverModel(BeaverModel.createBodyLayer().bakeRoot());
        var s=new BeaverRenderState();
        for(boolean kit:new boolean[]{false,true})for(int i=0;i<=16;i++) {
            s.isBaby=kit;
            s.ageInTicks=32+i;
            s.stroke=i/16F;
            s.bank=.5F;
            s.swim=0;
            model.setupAnim(s);
            float y=model.body.y,tail=model.tail.yRot;
            float right=model.paws[2].xRot,left=model.paws[3].xRot;
            assertEquals(.98F*s.stroke,model.paws[0].xRot,1e-6F);
            assertEquals(2*1.27F*s.stroke,left+right,1e-5F);
            s.swim=1;
            model.setupAnim(s);
            assertEquals(y,model.body.y);
            assertEquals(tail,model.tail.yRot);
            assertEquals(right,model.paws[2].xRot);
            assertEquals(left,model.paws[3].xRot);
        }
    }

    @Test void toesClearTheBankWhileTheLastKickUnwinds() {
        var root=BeaverModel.createBodyLayer().bakeRoot();
        var model=new BeaverModel(root);
        var s=new BeaverRenderState();
        s.bank=1;
        for(boolean kit:new boolean[]{false,true})for(int i=0;i<32;i++)for(int step=0;step<=12;step++) {
            s.isBaby=kit;
            s.stroke=step/16F;
            s.ageInTicks=i+step*.25F;
            model.setupAnim(s);
            float[] bottom={0};
            root.visit(new PoseStack(),(pose,path,n,c)->{
                if(!path.contains("/paw_")&&!path.contains("/foot_"))return;
                for(var face:c.polygons)for(var v:face.vertices()) {
                    var point=pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                    bottom[0]=Math.max(bottom[0],point.y);
                }
            });
            assertTrue(bottom[0]<=1.501F,"toe through bank");
            if(step==0)assertEquals(1.5F,bottom[0],.0001F);
        }
    }

    @Test void aFinishingStrokeUsesTheWaterFlagForSharing() {
        var state=new BeaverRenderState();
        state.isBaby=true;
        state.meal=1;
        state.stroke=0;
        state.swim=1;
        assertEquals(-1,state.sharingTime());
        state.stroke=1;
        state.swim=0;
        assertEquals(1,state.sharingTime());
    }
}
