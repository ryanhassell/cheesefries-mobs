package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GorillaRigTests {
    private static float bottom(ModelPart... parts) {
        var stack=new PoseStack();
        for(int i=0;i<parts.length-1;i++)parts[i].translateAndRotate(stack);
        float[] down={-100};
        parts[parts.length-1].visit(stack,(pose,path,i,cube)->{
            if(!path.isEmpty())return;
            for(var face:cube.polygons)for(var v:face.vertices()) {
                var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ())).mul(16);
                down[0]=Math.max(down[0],p.y);
            }
        });
        return down[0];
    }
    @Test void knucklesAndHindFeetCarryTheStride() {
        var model=new GorillaRenderer.Model(GorillaRenderer.Model.layer().bakeRoot(),false);
        var state=new GorillaRenderer.State();
        state.walkAnimationSpeed=1;
        for(int i=0;i<=100;i++) {
            state.walkAnimationPos=i*2.1F/100;
            model.setupAnim(state);
            float lowest=0;
            for(int side=0;side<2;side++) {
                float hand=bottom(model.body,model.chest,model.limbs[side],model.hands[side]);
                float foot=bottom(model.body,model.limbs[2+side]);
                lowest=Math.max(lowest,Math.max(hand,foot));
            }
            assertEquals(24,lowest,.025,"ground at "+i);
        }
    }
    // The chest front is 4.7 units along its local Y axis when the torso rears.
    private static float contact(GorillaRenderer.Model m,int side) {
        var pose=new PoseStack();
        m.limbs[side].translateAndRotate(pose);
        m.hands[side].translateAndRotate(pose);
        float first=Float.POSITIVE_INFINITY;
        for(float x:new float[]{-2.18F,2.82F})for(float z:new float[]{-4.3F,1.7F}) {
            var p=pose.last().pose().transformPosition(new Vector3f((side==0?x:-x),7.8F,z).div(16)).mul(16);
            if(Math.abs(p.x)<6&&p.z>-7&&p.z<3)first=Math.min(first,p.y);
        }
        return first;
    }
    @Test void theSilverbackRearsAndAlternatesHisHands() {
        var model=new GorillaRenderer.Model(GorillaRenderer.Model.layer().bakeRoot(),false);
        var state=new GorillaRenderer.State();
        state.rise=1;
        state.beats=6;
        model.setupAnim(state);
        assertTrue(model.body.xRot<-1.2F);
        assertTrue(model.hands[0].xRot<model.hands[1].xRot);
        assertEquals(4.7F,contact(model,0),.16F);
        assertTrue(contact(model,1)>7);
        state.beats=10;
        model.setupAnim(state);
        assertTrue(model.hands[0].xRot>model.hands[1].xRot);
        assertEquals(4.7F,contact(model,1),.16F);
        assertTrue(contact(model,0)>7);
        for(int i=0;i<2;i++) {
            assertEquals(24,bottom(model.body,model.limbs[i+2]),.04F);
            assertTrue(bottom(model.body,model.chest,model.limbs[i],model.hands[i])<15);
        }
    }
    @Test void theInfantTucksBothHindLegsWhileHoldingOn() {
        var model=new GorillaRenderer.Model(GorillaRenderer.Model.infant().bakeRoot(),true);
        var state=new GorillaRenderer.State();
        state.isBaby=state.riding=true;
        model.setupAnim(state);
        for(int i=0;i<2;i++) {
            assertTrue(model.limbs[i].xRot<-.7F);
            assertTrue(model.limbs[i+2].xRot>.6F);
        }
        state.riding=false;
        model.setupAnim(state);
        for(var part:model.limbs)assertEquals(24,bottom(model.body,part),.005F);
    }
}
