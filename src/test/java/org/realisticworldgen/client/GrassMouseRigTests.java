package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GrassMouseRigTests {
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
    @Test void noseAndTailClearGroundWhenSniffingAndRunning() {
        var model=new GrassMouseRenderer.Model(GrassMouseRenderer.Model.layer().bakeRoot());
        var state=new GrassMouseRenderer.State();
        for(int i=0;i<120;i++) {
            state.ageInTicks=i;
            state.walkAnimationSpeed=i>60?1:0;
            state.walkAnimationPos=i*.12F;
            state.sniff=i<60?i/60F:0;
            model.setupAnim(state);
            float tip=bottom(model.body,model.tail,model.tip);
            assertTrue(tip<=24.01,"tail "+tip);
            assertTrue(bottom(model.body,model.head,model.nose)<24);
            for(var foot:model.legs)assertTrue(bottom(model.body,foot)<24.05,"foot "+bottom(model.body,foot));
        }
    }
    @Test void listensOnHindFeet() {
        var model=new GrassMouseRenderer.Model(GrassMouseRenderer.Model.layer().bakeRoot());
        var state=new GrassMouseRenderer.State();
        state.sniff=1;
        model.setupAnim(state);
        assertTrue(bottom(model.body,model.legs[0])<23);
        assertEquals(24,bottom(model.body,model.legs[2]),.03);
    }
}
