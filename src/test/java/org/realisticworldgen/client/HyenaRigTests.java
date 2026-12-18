package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HyenaRigTests {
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
        var model=new HyenaRenderer.Model(HyenaRenderer.Model.layer().bakeRoot());
        var state=new HyenaRenderer.State();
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
    @Test void headReachesTheMealWithoutPassingThroughTheGround() {
        var model=new HyenaRenderer.Model(HyenaRenderer.Model.layer().bakeRoot());
        var state=new HyenaRenderer.State();
        state.lower=1;
        for(int i=0;i<=70;i++) {
            state.ageInTicks=i;
            model.setupAnim(state);
            float jaw=bottom(model.body,model.neck,model.head,model.head.getChild("muzzle"));
            assertTrue(jaw>21&&jaw<=24,"jaw "+jaw);
        }
    }
    @Test void listenerRaisesHeadAndRetreatPinsBothEars() {
        var model=new HyenaRenderer.Model(HyenaRenderer.Model.layer().bakeRoot());
        var state=new HyenaRenderer.State();
        model.setupAnim(state);
        float resting=bottom(model.body,model.neck,model.head);
        state.alert=1;
        model.setupAnim(state);
        assertTrue(bottom(model.body,model.neck,model.head)<resting-2);
        state.alert=0;
        state.ears=1;
        model.setupAnim(state);
        assertTrue(model.earR.xRot<-.8F&&model.earL.xRot<-.8F);
        assertTrue(model.tail.xRot<-1.4F);
    }
}
