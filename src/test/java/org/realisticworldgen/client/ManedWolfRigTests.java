package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ManedWolfRigTests {
    private static float bottom(ModelPart... parts) {return extent(false,parts);}
    private static float extent(boolean forward,ModelPart... parts) {
        var stack=new PoseStack();
        for(int i=0;i<parts.length-1;i++)parts[i].translateAndRotate(stack);
        float[] down={-100};
        parts[parts.length-1].visit(stack,(pose,path,i,cube)->{
            if(!path.isEmpty())return;
            for(var face:cube.polygons)for(var v:face.vertices()) {
                var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ())).mul(16);
                down[0]=Math.max(down[0],forward?-p.z:p.y);
            }
        });
        return down[0];
    }
    @Test void pawsKeepContactAtEverySpeed() {
        var model=new ManedWolfRenderer.Model(ManedWolfRenderer.Model.layer().bakeRoot());
        var state=new ManedWolfRenderer.State();
        for(float speed:new float[]{0,.37F,.59F,1}) {
            state.walkAnimationSpeed=speed;
            for(int i=0;i<=140;i++) {
                state.walkAnimationPos=i*.14F;
                state.ageInTicks=i;
                model.setupAnim(state);
                float lowest=0;
                for(int j=0;j<4;j++) {
                    float paw=bottom(model.body,model.legs[j],model.shins[j]);
                    if(speed==0)assertEquals(24,paw,.025);
                    lowest=Math.max(lowest,paw);
                }
                assertEquals(24,lowest,.025);
            }
        }
    }
    @Test void tapsOnlyOneFootAndKeepsChinOffTheGround() {
        var model=new ManedWolfRenderer.Model(ManedWolfRenderer.Model.layer().bakeRoot());
        var state=new ManedWolfRenderer.State();
        for(int i=0;i<=40;i++) {
            state.crouch=Math.min(1,i/12F);
            state.tap=i<12?0:i<20?1:0;
            if(i>20) {state.crouch=0;state.land=1;}
            model.setupAnim(state);
            float nose=bottom(model.body,model.neck,model.head,model.muzzle);
            assertTrue(nose<24,"nose "+nose);
            for(int j=0;j<4;j++) {
                assertEquals(j==0&&state.tap==1?22.47:24,bottom(model.body,model.legs[j],model.shins[j]),.025);
                assertTrue(Math.abs(model.legs[j].z-(j<2?-5.75F:5.7F))<1.6,"slide "+model.legs[j].z);
            }
        }
    }
    @Test void springFoldsBothForepaws() {
        var model=new ManedWolfRenderer.Model(ManedWolfRenderer.Model.layer().bakeRoot());
        var state=new ManedWolfRenderer.State();
        state.air=1;
        model.setupAnim(state);
        assertTrue(model.shins[0].xRot<-1&&model.shins[1].xRot<-1);
        assertTrue(model.head.xRot>.6&&model.tail.xRot>-.33);
    }
}
