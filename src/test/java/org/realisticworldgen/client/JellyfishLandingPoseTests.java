package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class JellyfishLandingPoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void rockingBellClearsTheBedAndRosetteFitsItsLandingSpace() {
        var root=UpsideDownJellyfishModel.createBodyLayer().bakeRoot();
        var model=new UpsideDownJellyfishModel(root);
        var state=new UpsideDownJellyfishRenderState();
        for(float flight:new float[]{0,.25F,.5F,1}) {
            state.flight=flight;
            float[] limits={0,0,0};
            for(int k=0;k<256;k++) {
                state.pulse=(k%32)/32F;
                state.ageInTicks=40+k*1.3F;
                state.individual=k*.236F%1;
                model.setupAnim(state);
                root.visit(new PoseStack(),(matrix,path,index,cube)->{
                    for(var face:cube.polygons)for(var v:face.vertices()) {
                        var p=matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                        assertTrue(p.y<=1.50001F,()->path+" clipped the bed");
                        limits[0]=Math.max(limits[0],p.y);
                        limits[1]=Math.max(limits[1],1.5F-p.y);
                        limits[2]=Math.max(limits[2],(float)Math.hypot(p.x,p.z));
                    }
                });
            }
            assertTrue(limits[0]>1.49F,"bell still comes to the bed");
            assertTrue(limits[1]>.60F&&limits[1]<.86F);
            assertTrue(limits[2]>.30F&&limits[2]<.38F);
        }
    }
}
