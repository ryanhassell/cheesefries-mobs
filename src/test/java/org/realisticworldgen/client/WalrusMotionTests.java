package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WalrusMotionTests {
    @Test void teethAndPaddlesStayAboveTheFloorOverTheWholeStroke() {
        var root=WalrusModel.createBodyLayer().bakeRoot();
        var model=new WalrusModel(root);
        var state=new WalrusRenderState();
        for(int action=0;action<11;action++) {
            for(int i=0;i<=120;i++) {
                float amount=Math.min(1,Math.min(i,120-i)/15F);
                state.ageInTicks=i;
                state.individual=.77F;
                state.walkAnimationPos=.08F*i;
                state.walkAnimationSpeed=action==0||action==10?amount:0;
                state.hauled=action<6?1:0;
                state.doze=action==1?amount:0;
                state.shove=action==2?amount:0;
                state.spar=action==3?amount:0;
                state.bellow=action==4?amount:0;
                state.heaped=action==5;
                state.lever=action==6?amount:0;
                state.root=action==7?amount:0;
                state.dive=action==8?amount:0;
                state.threat=action==9?amount:0;
                model.setupAnim(state);
                float[] low={-100};
                root.visit(new PoseStack(),(pose,path,index,box)->{
                    for(var face:box.polygons)for(var vertex:face.vertices()) {
                        var v=pose.pose().transformPosition(vertex.worldX(),vertex.worldY(),vertex.worldZ(),new org.joml.Vector3f());
                        low[0]=Math.max(low[0],v.y*16);
                    }
                });
                assertTrue(low[0]<=24.001F,"floor at action "+action+" tick "+i);
                if(action<6||state.root==1)assertEquals(24,low[0],.001F);
            }
        }
    }
}
