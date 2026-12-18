package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GemsbokRigTests {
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
        var model=new GemsbokRenderer.Model(GemsbokRenderer.Model.layer().bakeRoot());
        var state=new GemsbokRenderer.State();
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
    @Test void shadeLowersTheHeadAndTurnsOneEar() {
        var model=new GemsbokRenderer.Model(GemsbokRenderer.Model.layer().bakeRoot());
        var state=new GemsbokRenderer.State();
        model.setupAnim(state);
        float ear=model.earR.xRot,neck=model.neck.xRot;
        state.shade=1;
        model.setupAnim(state);
        assertTrue(model.earR.xRot<ear-.5F&&model.neck.xRot>neck+.2F);
        assertTrue(model.hornR.zRot>0&&model.hornL.zRot<0);
        for(var leg:model.legs)assertEquals(24,bottom(model.body,leg),.025);
    }
    @Test void sunMovesFromEastToWestAndRestEndsAtDusk() {
        assertEquals(1,org.realisticworldgen.fabric.fauna.CanopySun.slope(3000),.0001);
        assertEquals(0,org.realisticworldgen.fabric.fauna.CanopySun.slope(6000),.0001);
        assertEquals(-1,org.realisticworldgen.fabric.fauna.CanopySun.slope(33000),.0001);
        assertTrue(Double.isNaN(org.realisticworldgen.fabric.fauna.CanopySun.slope(12000)));
        assertTrue(Double.isNaN(org.realisticworldgen.fabric.fauna.CanopySun.slope(-6000)));
    }
}
