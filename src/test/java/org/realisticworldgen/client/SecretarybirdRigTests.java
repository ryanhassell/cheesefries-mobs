package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SecretarybirdRigTests {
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
    @Test void everyStrideHasOnePlantedFoot() {
        var model=new SecretarybirdRenderer.Model(SecretarybirdRenderer.Model.layer().bakeRoot());
        var state=new SecretarybirdRenderer.State();
        for(float speed:new float[]{0,.41F,.73F,1}) {
            state.walkAnimationSpeed=speed;
            for(int i=0;i<=140;i++) {
                state.ageInTicks=i;
                state.walkAnimationPos=i*.14F;
                model.setupAnim(state);
                float lowest=0;
                for(int j=0;j<2;j++)lowest=Math.max(lowest,bottom(model.body,model.legs[j],model.shins[j],model.feet[j]));
                assertEquals(24,lowest,.02);
            }
        }
    }
    @Test void twoDistinctStampsWithOneSupportLeg() {
        var model=new SecretarybirdRenderer.Model(SecretarybirdRenderer.Model.layer().bakeRoot());
        var state=new SecretarybirdRenderer.State();
        state.focus=1;
        for(int i=0;i<17;i++) {
            state.beat=i;
            model.setupAnim(state);
            assertEquals(24,bottom(model.body,model.legs[1],model.shins[1],model.feet[1]),.02);
            float toe=bottom(model.body,model.legs[0],model.shins[0],model.feet[0]);
            assertTrue(toe<=24.01F,"toe "+toe);
            if(i==3||i==9)assertTrue(toe<21);
            if(i==5||i==11) {
                assertEquals(24,toe,.02);
                assertTrue(extent(true,model.body,model.legs[0],model.shins[0],model.feet[0])>7);
            }
        }
    }
    @Test void wristsFollowEachStrokeAndLongLegsStreamBehind() {
        var model=new SecretarybirdRenderer.Model(SecretarybirdRenderer.Model.layer().bakeRoot());
        var state=new SecretarybirdRenderer.State();
        state.spread=1;
        float high=0,low=0;
        for(int i=0;i<=120;i++) {
            state.ageInTicks=i*.2F;
            model.setupAnim(state);
            high=Math.min(high,model.arms[0].zRot);
            low=Math.max(low,model.arms[0].zRot);
            assertEquals(-model.arms[0].zRot,model.arms[1].zRot,.01);
            assertEquals(-model.hands[0].zRot,model.hands[1].zRot,.01);
            assertTrue(Math.abs(model.hands[0].yRot)<.21F);
            for(int j=0;j<2;j++)assertTrue(extent(true,model.body,model.legs[j],model.shins[j],model.feet[j])<-10);
        }
        assertTrue(high<-.86F&&low>.48F);
    }
}
