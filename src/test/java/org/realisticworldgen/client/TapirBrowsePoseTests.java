package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TapirBrowsePoseTests {
    @Test void curlReachesThePlantWithoutLiftingTheFeetEvenWhenLookingDown() {
        var model=new TapirRenderer.Model(TapirRenderer.Model.layer().bakeRoot());
        var state=new TapirRenderer.State();
        var stack=new PoseStack();
        var point=new Vector3f();
        state.grounded=true;
        state.xRot=14;
        state.yRot=24;
        float low=2,high=0;
        for(int tick=0;tick<56;tick++) {
            state.ageInTicks=tick;
            state.browse=Math.min(1,Math.min(tick,55-tick)*.09F);
            model.setupAnim(state);
            float[] edge={2,0,2,2,2,2};
            model.root().visit(stack,(pose,path,index,cube)->{
                int part=switch(path) {
                    case "/body/neck/head/bridge/lip" -> 0;
                    case "/body/near" -> 2;
                    case "/body/far" -> 3;
                    case "/body/haunch" -> 4;
                    case "/body/hind" -> 5;
                    default -> -1;
                };
                if(part<0)return;
                for(var face:cube.polygons)for(var v:face.vertices()) {
                    pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                    edge[part]=Math.min(edge[part],1.5F-point.y);
                    if(part==0)edge[1]=Math.max(edge[1],-point.z);
                }
            });
            for(int foot=2;foot<=5;foot++)assertEquals(0,edge[foot],.0001);
            assertTrue(edge[0]>.01F);
            if(state.browse==0)assertTrue(edge[0]>.3F);
            if(state.browse==1) {
                assertTrue(edge[0]<.16F);
                assertTrue(edge[1]>1.30F&&edge[1]<1.47F);
                low=Math.min(low,model.lip.xRot);
                high=Math.max(high,model.lip.xRot);
            }
        }
        assertTrue(high-low>.28F,"tip should curl and release");
    }

    @Test void movementAndWaterOverrideAResidualSniff() {
        var model=new TapirRenderer.Model(TapirRenderer.Model.layer().bakeRoot());
        var state=new TapirRenderer.State();
        state.ageInTicks=19;
        for(int mode=0;mode<2;mode++) {
            state.wet=state.ford=mode;
            state.walkAnimationSpeed=1-mode;
            state.browse=0;
            model.setupAnim(state);
            float neck=model.neck.xRot,lip=model.lip.xRot;
            state.browse=1;
            model.setupAnim(state);
            assertEquals(neck,model.neck.xRot);
            assertEquals(lip,model.lip.xRot);
        }
    }
}
