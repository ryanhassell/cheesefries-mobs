package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PorcupineRigTests {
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
    @Test void reverseAndForwardStepsKeepGroundContact() {
        var model=new PorcupineRenderer.Model(PorcupineRenderer.Model.layer().bakeRoot());
        var state=new PorcupineRenderer.State();
        for(boolean back:new boolean[]{true,false})for(float speed:new float[]{0,.38F,1}) {
            state.backing=back;
            state.walkAnimationSpeed=speed;
            for(int i=0;i<=120;i++) {
                state.walkAnimationPos=i*.14F;
                state.ageInTicks=i;
                model.setupAnim(state);
                float lowest=0;
                for(var leg:model.legs)lowest=Math.max(lowest,bottom(model.body,leg));
                assertEquals(24,lowest,.025);
            }
        }
    }
    @Test void quillsRiseAndFlanksOpenBothWays() {
        var model=new PorcupineRenderer.Model(PorcupineRenderer.Model.layer().bakeRoot());
        var state=new PorcupineRenderer.State();
        for(int i=0;i<=100;i++) {
            state.fan=i*.01F;
            model.setupAnim(state);
            assertEquals(-model.flanks[0].yRot,model.flanks[1].yRot,.001);
            assertEquals(-model.barbs[0].yRot,model.barbs[1].yRot,.001);
            assertTrue(model.mane.xRot+model.head.xRot<.35F);
        }
        assertTrue(model.cape.xRot>.71F&&model.flanks[0].xRot>.48F&&model.barbs[0].yRot>.23F);
    }
    @Test void tailOscillatesDuringTheWarning() {
        var model=new PorcupineRenderer.Model(PorcupineRenderer.Model.layer().bakeRoot());
        var state=new PorcupineRenderer.State();
        state.rattle=state.fan=1;
        float left=0,right=0;
        for(int i=0;i<=56;i++) {
            state.ageInTicks=i*.5F;
            model.setupAnim(state);
            left=Math.min(left,model.tail.yRot);
            right=Math.max(right,model.tail.yRot);
        }
        assertTrue(left<-.27F&&right>.27F);
        state.rattle=state.fan=0;
        model.setupAnim(state);
        assertEquals(0,model.tail.yRot,.001);
        assertEquals(.105F,model.cape.xRot,.001);
    }
}
