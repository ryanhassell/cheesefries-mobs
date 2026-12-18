package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SpiderMonkeyRigTests {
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
    @Test void knucklesAndHindFeetCarryTheStride() {
        var model=new SpiderMonkeyRenderer.Model(SpiderMonkeyRenderer.Model.layer().bakeRoot());
        var state=new SpiderMonkeyRenderer.State();
        state.walkAnimationSpeed=1;
        for(int i=0;i<=100;i++) {
            state.walkAnimationPos=i*2.1F/100;
            model.setupAnim(state);
            float lowest=0;
            for(int side=0;side<2;side++) {
                float hand=bottom(model.body,model.limbs[side]);
                float foot=bottom(model.body,model.limbs[2+side]);
                lowest=Math.max(lowest,Math.max(hand,foot));
            }
            assertEquals(24,lowest,.025,"ground at "+i);
        }
    }
    @Test void tailStaysOnBranchDuringSwing() {
        var model=new SpiderMonkeyRenderer.Model(SpiderMonkeyRenderer.Model.layer().bakeRoot());
        var state=new SpiderMonkeyRenderer.State();
        state.climb=state.hang=1;
        float min=100,max=-100;
        for(int i=0;i<100;i++) {
            state.ageInTicks=i;
            model.setupAnim(state);
            var stack=new PoseStack();
            model.body.translateAndRotate(stack);
            model.tail.translateAndRotate(stack);
            model.curl.translateAndRotate(stack);
            model.hook.translateAndRotate(stack);
            var tip=stack.last().pose().transformPosition(new Vector3f(0,-1.88F/16,0)).mul(16);
            assertEquals(24-1.38F*16,tip.y,.02F);
            assertEquals(.7F,tip.z,.02F);
            min=Math.min(min,model.body.xRot);
            max=Math.max(max,model.body.xRot);
        }
        assertTrue(max-min>.25F);
    }
    @Test void limbsReachInDiagonalPairsWhenClimbing() {
        var model=new SpiderMonkeyRenderer.Model(SpiderMonkeyRenderer.Model.layer().bakeRoot());
        var state=new SpiderMonkeyRenderer.State();
        state.climb=1;
        for(float sign:new float[]{-1,1}) {
            state.step=sign*1.57F;
            model.setupAnim(state);
            assertTrue((model.limbs[0].xRot-model.limbs[1].xRot)*sign>.9F);
            assertTrue((model.limbs[3].xRot-model.limbs[2].xRot)*sign>.7F);
        }
    }
}
