package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TapirDrinkPoseTests {
    private final TapirRenderer.Model model=new TapirRenderer.Model(TapirRenderer.Model.layer().bakeRoot());
    private final TapirRenderer.State state=new TapirRenderer.State();

    @Test void trunkDipsThroughTheSurfaceWithoutLiftingTheFeet() {
        var stack=new PoseStack();
        var point=new Vector3f();
        state.grounded=true;
        float highest=-2,lowest=2;
        for(int t=0;t<=80;t++) {
            state.ageInTicks=t;
            state.xRot=t%2==0?14:-14;
            state.yRot=t%4<2?24:-24;
            state.drink=Math.min(1,Math.min(t,80-t)*.1F);
            model.setupAnim(state);
            float[] low={2,2,2,2,2,2};
            float[] reach={0};
            model.root().visit(stack,(pose,path,index,cube)->{
                int k=switch(path) {
                    case "/body/neck/head/bridge/lip"->0;
                    case "/body/neck/head/bridge"->1;
                    case "/body/near"->2;
                    case "/body/far"->3;
                    case "/body/haunch"->4;
                    case "/body/hind"->5;
                    default->-1;
                };
                if(k<0)return;
                for(var face:cube.polygons)for(var v:face.vertices()) {
                    pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                    if(1.5F-point.y<low[k]) {
                        low[k]=1.5F-point.y;
                        if(k==0)reach[0]=-point.z;
                    }
                }
            });
            for(int i=2;i<6;i++)assertEquals(0,low[i],.001F);
            assertTrue(low[1]>0);
            if(state.drink==0)assertTrue(low[0]>.3F);
            if(state.drink==1) {
                assertTrue(low[0]<-1F/9&&low[0]>-.17F);
                assertEquals(1,reach[0],.04F);
                highest=Math.max(highest,low[0]);
                lowest=Math.min(lowest,low[0]);
            }
        }
        assertTrue(highest-lowest>.025F);
    }

    @Test void movementWaterBrowseAndRestOverrideTheDip() {
        for(int k=0;k<6;k++) {
            state.grounded=k!=0;
            state.walkAnimationSpeed=k==1?1:0;
            state.wet=k==2?1:0;
            state.ford=k==3?1:0;
            state.browse=k==4?1:0;
            state.rest=k==5?1:0;
            state.drink=0;
            model.setupAnim(state);
            float neck=model.neck.xRot,lip=model.lip.xRot;
            state.drink=1;
            model.setupAnim(state);
            assertEquals(neck,model.neck.xRot,.001F);
            assertEquals(lip,model.lip.xRot,.001F);
        }
    }
}
