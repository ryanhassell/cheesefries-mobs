package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class PenguinShadowTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static EntityRendererProvider.Context context() {
        return new EntityRendererProvider.Context(null,null,null,null,null,null,null,null,null,null,null) {
            @Override public ModelPart bakeLayer(ModelLayerLocation layer) {
                for(var design:PenguinModel.Design.values())
                    if(layer.equals(PenguinRenderer.layer(design)))return PenguinModel.createBodyLayer(design).bakeRoot();
                throw new AssertionError(layer);
            }
        };
    }

    @Test void adelieChickShadowFollowsDrawScale() {check(PenguinRenderer.adelie(context()),.40F);}
    @Test void emperorChickShadowFollowsDrawScale() {check(PenguinRenderer.emperor(context()),.50F);}

    private static void check(PenguinRenderer renderer,float radius) {
        var s=renderer.createRenderState();
        for(float scale:new float[]{1,.75F,1.5F}) {
            s.scale=scale;
            s.isBaby=true;
            s.ageScale=.5F;
            for(int percent=0;percent<=100;percent++) {
                s.growth=percent/100F;
                var pose=new PoseStack();
                pose.scale(scale,scale,scale);
                renderer.scale(s,pose);
                assertEquals(radius*pose.last().pose().m00(),renderer.getShadowRadius(s),1e-6F);
                assertEquals(.5F,s.ageScale);
            }
            s.isBaby=false;
            s.ageScale=1;
            assertEquals(radius*scale,renderer.getShadowRadius(s),1e-6F);
        }
    }
}
