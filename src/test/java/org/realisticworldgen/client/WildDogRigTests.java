package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WildDogRigTests {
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
        var model=new WildDogRenderer.Model(WildDogRenderer.Model.layer().bakeRoot());
        var state=new WildDogRenderer.State();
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
    @Test void greetsWithFastHighTailSweepingBothWays() {
        var model=new WildDogRenderer.Model(WildDogRenderer.Model.layer().bakeRoot());
        var state=new WildDogRenderer.State();
        state.greet=1;
        int turns=0;
        float last=0;
        for(int i=0;i<=40;i++) {
            state.ageInTicks=i;
            model.setupAnim(state);
            assertTrue(model.tail.xRot>.3);
            if(last*model.tail.yRot<0)turns++;
            last=model.tail.yRot;
            assertEquals(24,bottom(model.body,model.legs[3],model.shins[3]),.025);
        }
        assertTrue(turns>=7);
    }
    @Test void hunterLevelsNeckAndSweepsEarsBack() {
        var model=new WildDogRenderer.Model(WildDogRenderer.Model.layer().bakeRoot());
        var state=new WildDogRenderer.State();
        state.sprint=state.walkAnimationSpeed=1;
        model.setupAnim(state);
        assertTrue(model.earR.xRot<-.38&&model.earL.xRot<-.38);
        assertTrue(Math.abs(model.neck.xRot)<.2);
        assertTrue(bottom(model.body,model.neck,model.head,model.head.getChild("muzzle"))<19);
    }
}
