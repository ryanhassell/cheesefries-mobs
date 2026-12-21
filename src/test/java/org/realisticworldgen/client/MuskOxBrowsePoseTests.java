package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MuskOxBrowsePoseTests {
    @Test void lipPullsUpThroughThirteenPixelBushAndAllFourFeetStayPlanted() {
        for(boolean calf:new boolean[]{false,true}) {
            var root=(calf?MuskOxModel.createCalfLayer():MuskOxModel.createBodyLayer()).bakeRoot();
            var model=new MuskOxModel(root,calf);
            var matrix=new PoseStack();
            var point=new Vector3f();
            var s=new MuskOxRenderState();
            s.isBaby=calf;
            float low=100,high=0;
            for(int i=0;i<=200;i++) {
                s.ageInTicks=i*.5F;
                s.browse=Math.min(1,Math.min(i*.05F,(200-i)*.05F));
                model.setupAnim(s);
                float[] feet=new float[4];
                float[] lip=new float[3];
                root.visit(matrix,(pose,path,index,cube)->{
                    if(path.endsWith("/muzzle")) {
                        pose.pose().transformPosition(0,(calf?3:5)/16F,(calf?-2:-4)/16F,point);
                        lip[0]=16*point.x;
                        lip[1]=24-16*point.y;
                        lip[2]=-16*point.z;
                    }
                    if(!path.endsWith("/hoof"))return;
                    int leg=path.charAt(path.indexOf("thigh")+5)-'0';
                    for(var face:cube.polygons)for(var vertex:face.vertices()) {
                        pose.pose().transformPosition(vertex.worldX(),vertex.worldY(),vertex.worldZ(),point);
                        feet[leg]=Math.max(feet[leg],16*point.y);
                    }
                });
                for(float bottom:feet)assertEquals(24,bottom,.55F);
                if(s.browse<1)continue;
                assertTrue(lip[1]>3&&lip[1]<13);
                assertEquals(0,lip[0],2);
                assertEquals(calf?14:25,lip[2],3);
                low=Math.min(low,lip[1]);
                high=Math.max(high,lip[1]);
            }
            assertTrue(high-low>(calf?1.8F:3));
        }
    }

    @Test void defenseMovementSaltAndOrdinaryGrazingWinOverTheLastBrowseFrame() {
        for(int action=0;action<5;action++) {
            var root=MuskOxModel.createBodyLayer().bakeRoot();
            var model=new MuskOxModel(root);
            var state=new MuskOxRenderState();
            state.ageInTicks=7;
            state.ring=action==0?.1F:0;
            state.charge=action==1?1:0;
            state.lick=action==2?1:0;
            state.graze=action==3?1:0;
            state.walkAnimationSpeed=action==4?1:0;
            model.setupAnim(state);
            var neck=root.getChild("body").getChild("neck");
            var head=neck.getChild("head");
            var lip=head.getChild("muzzle");
            float pitch=neck.xRot,turn=head.yRot,chew=lip.xRot;
            state.browse=1;
            model.setupAnim(state);
            assertEquals(pitch,neck.xRot);
            assertEquals(turn,head.yRot);
            assertEquals(chew,lip.xRot);
        }
    }
}
