package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GharialBankPoseTests {
    @Test void snoutLiftsAboveTheBankAndBothForefeetStayPlanted() {
        var root=GharialRenderer.Model.layer().bakeRoot();
        var model=new GharialRenderer.Model(root);
        var s=new GharialRenderer.State();
        s.grounded=true;
        for(float look:new float[]{-36,0,36})for(int i=0;i<=180;i++) {
            s.yRot=look;
            s.ageInTicks=i;
            s.bask=Math.clamp(Math.min(i/20F,(180-i)/5F),0F,1F);
            model.setupAnim(s);
            float[] extent={0,1,0,0,0,0};
            root.visit(new PoseStack(),(pose,path,index,cube)->{
                boolean head=path.contains("/neck");
                if(!head&&!path.contains("/arm_"))return;
                for(var face:cube.polygons)for(var vertex:face.vertices()) {
                    var p=pose.pose().transformPosition(vertex.worldX(),vertex.worldY(),vertex.worldZ(),new Vector3f());
                    if(head) {
                        extent[0]=Math.max(extent[0],1.5F-p.y);
                        extent[1]=Math.min(extent[1],1.5F-p.y);
                        extent[2]=Math.max(extent[2],Math.abs(p.x));
                        extent[3]=Math.max(extent[3],-p.z);
                    } else {
                        int j=path.endsWith("_r")?4:5;
                        extent[j]=Math.max(extent[j],p.y);
                    }
                }
            });
            assertTrue(extent[0]<1&&extent[1]>0&&extent[2]<1&&extent[3]<2.03,java.util.Arrays.toString(extent));
            assertEquals(1.5F,extent[4],.012F);
            assertEquals(1.5F,extent[5],.012F);
            if(s.bask==1) {
                assertTrue(model.lower.xRot>.25F);
                assertTrue(extent[0]>.65F);
            } else if(s.bask==0)assertEquals(0F,model.lower.xRot,.001F);
        }
    }

    @Test void aSwimOrFullSweepCannotPickUpTheBaskingGape() {
        var model=new GharialRenderer.Model(GharialRenderer.Model.layer().bakeRoot());
        var s=new GharialRenderer.State();
        s.bask=1;
        s.swim=1;
        model.setupAnim(s);
        assertEquals(0F,model.lower.xRot,.001F);
        s.swim=0;
        s.grounded=true;
        s.sweep=-1;
        s.jaw=1;
        model.setupAnim(s);
        assertEquals(Math.toRadians(13),model.lower.xRot,.001);
    }
}
