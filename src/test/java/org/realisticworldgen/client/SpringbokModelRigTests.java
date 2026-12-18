package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SpringbokModelRigTests {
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
    @Test void hoovesHoldTheGroundAcrossBothGaits() {
        var model=new SpringbokRenderer.Model(SpringbokRenderer.Model.layer().bakeRoot());
        var state=new SpringbokRenderer.State();
        for(boolean baby:new boolean[]{false,true})for(float speed:new float[]{0,.37F,.675F,1}) {
            state.isBaby=baby;
            state.ageScale=baby?.56F:1;
            state.walkAnimationSpeed=speed;
            for(int i=0;i<=140;i++) {
                state.ageInTicks=i;
                state.walkAnimationPos=i*.14F;
                model.setupAnim(state);
                float lowest=0;
                for(var leg:model.legs)lowest=Math.max(lowest,bottom(model.body,leg));
                assertEquals(24,lowest,.025,"ground at "+i+" speed "+speed);
            }
        }
    }
    @Test void crestFlashesAsHeadDipsAndHindLegsTrail() {
        var model=new SpringbokRenderer.Model(SpringbokRenderer.Model.layer().bakeRoot());
        var state=new SpringbokRenderer.State();
        model.setupAnim(state);
        float y=model.crest.y;
        assertTrue(model.hornL.visible&&model.hornR.visible);
        state.flare=1;
        model.setupAnim(state);
        assertTrue(model.crest.y<y-2&&model.neck.xRot>1.4);
        assertTrue(model.legs[2].xRot>.4&&model.legs[3].xRot>.4);
        state.flare=0;
        model.setupAnim(state);
        assertEquals(y,model.crest.y,.001);
    }
    @Test void youngHaveNoHornsAndAdultsKeepBothHooks() {
        var model=new SpringbokRenderer.Model(SpringbokRenderer.Model.layer().bakeRoot());
        var state=new SpringbokRenderer.State();
        state.isBaby=true;
        state.ageScale=.56F;
        model.setupAnim(state);
        assertFalse(model.hornL.visible||model.hornR.visible);
        state.isBaby=false;
        model.setupAnim(state);
        assertTrue(model.hornL.visible&&model.hornR.visible);
        assertTrue(model.hornL.zRot<0&&model.hornL.zRot+model.tipL.zRot>0);
        assertTrue(model.hornR.zRot>0&&model.hornR.zRot+model.tipR.zRot<0);
    }
}
