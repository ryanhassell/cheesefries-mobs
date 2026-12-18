package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AardvarkRigTests {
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
    @Test void stridesLandOnClawsAndHindFeet() {
        var model=new AardvarkRenderer.Model(AardvarkRenderer.Model.layer().bakeRoot());
        var state=new AardvarkRenderer.State();
        for(float speed:new float[]{0,.47F,.62F,1}) {
            state.walkAnimationSpeed=speed;
            for(int i=0;i<=120;i++) {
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
    @Test void clawsAlternateAndClearTheFace() {
        var model=new AardvarkRenderer.Model(AardvarkRenderer.Model.layer().bakeRoot());
        var state=new AardvarkRenderer.State();
        state.shovel=1;
        int lifts=0;
        for(int i=0;i<130;i++) {
            state.ageInTicks=i*.25F;
            model.setupAnim(state);
            float support=0;
            for(int j=0;j<2;j++) {
                float paw=bottom(model.body,model.legs[j],model.shins[j]);
                support=Math.max(paw,support);
                if(paw<23) {
                    lifts++;
                    assertTrue(Math.abs(model.legs[j].x)>2.65F);
                }
            }
            assertEquals(24,support,.025);
            assertTrue(bottom(model.body,model.head,model.nose)<24);
        }
        assertTrue(lifts>30);
    }
    @Test void restingAndFeedingKeepNoseTailAndFeetOutOfGround() {
        var model=new AardvarkRenderer.Model(AardvarkRenderer.Model.layer().bakeRoot());
        var state=new AardvarkRenderer.State();
        for(int i=0;i<225;i++) {
            state.ageInTicks=i;
            state.rest=i>112?0:Math.min(1,i/40F);
            state.feed=i>112?1:0;
            model.setupAnim(state);
            float snout=bottom(model.body,model.head,model.nose);
            float tail=bottom(model.body,model.tail,model.tip);
            assertTrue(snout<24,"snout "+snout);
            assertTrue(tail<24,"tail "+tail);
            for(int j=0;j<4;j++) {
                float ankle=bottom(model.body,model.legs[j]);
                assertTrue(ankle<24.02F,"wrist "+ankle);
                assertEquals(24,bottom(model.body,model.legs[j],model.shins[j]),.025);
            }
        }
    }
}
