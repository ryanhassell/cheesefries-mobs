package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LemurRigTests {
    private static float[] extent(ModelPart root,ModelPart part) {
        var stack=new PoseStack();
        root.translateAndRotate(stack);
        float[] bounds={100,-100,-100};
        part.visit(stack,(pose,path,i,cube)->{
            if(!path.isEmpty())return;
            for(var face:cube.polygons)for(var v:face.vertices()) {
                var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ())).mul(16);
                bounds[0]=Math.min(bounds[0],p.z);
                bounds[1]=Math.max(bounds[1],p.z);
                bounds[2]=Math.max(bounds[2],p.y);
            }
        });
        return bounds;
    }
    @Test void handsClearFeetThroughEveryStrideAndDiagonalPairsLand() {
        var model=new RingTailedLemurRenderer.Model(RingTailedLemurRenderer.Model.layer().bakeRoot());
        var state=new RingTailedLemurRenderer.State();
        state.walkAnimationSpeed=1;
        for(int i=0;i<=96;i++) {
            state.walkAnimationPos=i*1.45F/96;
            model.setupAnim(state);
            float lowest=0;
            for(int side=0;side<2;side++) {
                var hand=extent(model.body,model.legs[side]);
                var heel=extent(model.body,model.legs[2+side]);
                assertTrue(hand[1]<heel[0],"overlap at "+i);
                lowest=Math.max(lowest,Math.max(hand[2],heel[2]));
            }
            assertEquals(24,lowest,.015,"ground at "+i);
        }
    }
    @Test void sittingKeepsTheRumpAndFeetAboveGroundAndSpreadsBothArms() {
        var model=new RingTailedLemurRenderer.Model(RingTailedLemurRenderer.Model.layer().bakeRoot());
        var state=new RingTailedLemurRenderer.State();
        for(int i=0;i<=50;i++) {
            state.sit=i/50F;
            model.setupAnim(state);
            for(var part:model.legs) {
                float floor=extent(model.body,part)[2];
                assertTrue(floor<=24.025F,"penetration at "+i+" y="+floor);
            }
        }
        assertTrue(model.legs[0].zRot<-1&&model.legs[1].zRot>1);
        assertEquals(0,model.body.xRot+model.flag.xRot+model.tail.xRot,.01);
    }
}
