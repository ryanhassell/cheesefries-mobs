package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BowerbirdRigTests {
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
    @Test void runningFeetDoNotDigThroughGround() {
        var model=new BowerbirdRenderer.Model(BowerbirdRenderer.Model.layer().bakeRoot());
        var state=new BowerbirdRenderer.State();
        for(float speed:new float[]{0,.29F,1}) {
            state.walkAnimationSpeed=speed;
            for(int n=0;n<90;n++) {
                state.ageInTicks=n;
                state.walkAnimationPos=n*.27F;
                model.setupAnim(state);
                float lowest=0;
                for(int i=0;i<2;i++)lowest=Math.max(lowest,bottom(model.body,model.legs[i],model.feet[i]));
                assertEquals(24,lowest,.025);
            }
        }
    }
    @Test void poweredFlightUsesShoulderAndWristOnBothSides() {
        var model=new BowerbirdRenderer.Model(BowerbirdRenderer.Model.layer().bakeRoot());
        var state=new BowerbirdRenderer.State();
        state.fly=1;
        state.show=1;
        float high=-1,low=1,wristHigh=-1,wristLow=1;
        for(int n=0;n<90;n++) {
            state.ageInTicks=n;
            model.setupAnim(state);
            float wing=model.arms[0].zRot,tip=model.hands[0].zRot;
            assertEquals(-wing,model.arms[1].zRot,.001);
            assertEquals(-tip,model.hands[1].zRot,.001);
            high=Math.max(high,wing);low=Math.min(low,wing);
            wristHigh=Math.max(wristHigh,tip);wristLow=Math.min(wristLow,tip);
            assertTrue(Math.abs(model.tail.xRot)<.4);
            assertTrue(bottom(model.body,model.legs[0],model.feet[0])<24);
        }
        assertTrue(high-low>1.2&&wristHigh-wristLow>.55);
    }
    @Test void quiveringBowOpensBothWings() {
        var model=new BowerbirdRenderer.Model(BowerbirdRenderer.Model.layer().bakeRoot());
        var state=new BowerbirdRenderer.State();
        state.show=1;
        float low=2,high=0;
        for(int i=0;i<60;i++) {
            state.ageInTicks=i;
            model.setupAnim(state);
            high=Math.max(high,model.arms[0].zRot);
            low=Math.min(low,model.arms[0].zRot);
            assertTrue(bottom(model.body,model.head,model.bill,model.bill.getChild("point"))<24);
        }
        assertTrue(high-low>.23&&high<1);
    }
}
