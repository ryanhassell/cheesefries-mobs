package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LyrebirdRigTests {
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
        var model=new LyrebirdRenderer.Model(LyrebirdRenderer.Model.layer().bakeRoot());
        var state=new LyrebirdRenderer.State();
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
        var model=new LyrebirdRenderer.Model(LyrebirdRenderer.Model.layer().bakeRoot());
        var state=new LyrebirdRenderer.State();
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
    @Test void fanOpensOverTheBackKeepingBothBarredTipsClear() {
        var model=new LyrebirdRenderer.Model(LyrebirdRenderer.Model.layer().bakeRoot());
        var state=new LyrebirdRenderer.State();
        for(int i=0;i<=60;i++) {
            state.ageInTicks=i;
            state.show=i/60F;
            model.setupAnim(state);
            for(var side:new String[]{"_r","_l"}) {
                var shaft=model.tail.getChild("shaft"+side);
                var hook=shaft.getChild("hook"+side);
                float end=bottom(model.body,model.tail,shaft,hook,hook.getChild("curl"+side));
                assertTrue(end<24,"tip "+end);
                if(i==60)assertTrue(end<13,"raised "+end);
            }
        }
        assertTrue(model.tail.xRot>2&&model.tail.getChild("fan_r").yRot>.38);
    }
}
