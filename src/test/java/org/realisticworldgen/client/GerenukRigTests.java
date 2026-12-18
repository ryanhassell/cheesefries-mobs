package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GerenukRigTests {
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
        var model=new GerenukRenderer.Model(GerenukRenderer.Model.layer().bakeRoot());
        var state=new GerenukRenderer.State();
        for(boolean baby:new boolean[]{false,true})for(float speed:new float[]{0,.37F,.675F,1}) {
            state.isBaby=baby;
            state.ageScale=baby?.57F:1;
            state.walkAnimationSpeed=speed;
            for(int i=0;i<=140;i++) {
                state.ageInTicks=i;
                state.walkAnimationPos=i*.14F;
                model.setupAnim(state);
                float lowest=0;
                for(int j=0;j<4;j++) {
                    float ground=j<2?bottom(model.body,model.legs[j]):
                            bottom(model.body,model.legs[j],model.shins[j-2]);
                    lowest=Math.max(lowest,ground);
                }
                assertEquals(24,lowest,.025,"ground at "+i+" speed "+speed);
            }
        }
    }
    @Test void bothHindHoovesBearWeightAsForeHoovesMeetBark() {
        var model=new GerenukRenderer.Model(GerenukRenderer.Model.layer().bakeRoot());
        var state=new GerenukRenderer.State();
        for(int i=0;i<=100;i++) {
            state.reach=i/100F;
            state.ageInTicks=i;
            model.setupAnim(state);
            for(int j=0;j<2;j++) {
                assertEquals(24,bottom(model.body,model.legs[j+2],model.shins[j]),.025);
                assertTrue(bottom(model.body,model.legs[j])<24.04F,"front "+i);
            }
        }
        var nose=model.head.getChild("nose");
        for(int i=0;i<2;i++)assertEquals(16,extent(true,model.body,model.legs[i]),.7);
        for(int i=15;i<78;i++) {
            state.feeding=i;
            model.setupAnim(state);
            float distance=extent(true,model.body,model.neck,model.head,nose);
            float height=24-bottom(model.body,model.neck,model.head,nose);
            assertTrue(distance>14&&distance<17&&height>=32&&height<40,"bite "+distance+" y "+height);
        }
    }
    @Test void adultMalesAloneHaveHorns() {
        var model=new GerenukRenderer.Model(GerenukRenderer.Model.layer().bakeRoot());
        var state=new GerenukRenderer.State();
        for(boolean kid:new boolean[]{false,true})for(boolean horns:new boolean[]{true,false}) {
            state.isBaby=kid;
            state.ageScale=kid?.57F:1;
            state.horned=horns;
            model.setupAnim(state);
            assertEquals(horns&&!kid,model.hornR.visible);
            assertEquals(horns&&!kid,model.hornL.visible);
        }
    }
}
