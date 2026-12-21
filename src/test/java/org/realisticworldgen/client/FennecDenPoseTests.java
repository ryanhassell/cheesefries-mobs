package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FennecDenPoseTests {
    private final ModelPart root=FennecModel.createBodyLayer().bakeRoot();
    private final FennecModel model=new FennecModel(root);
    private final FennecRenderState state=new FennecRenderState();

    private float top(String ear) {
        float[] highest={-Float.MAX_VALUE};
        root.visit(new PoseStack(),(pose,path,index,cube)->{
            if(!path.endsWith("/"+ear)||index!=1) return;
            for(var face:cube.polygons) for(var v:face.vertices()) {
                var corner=new Vector3f(v.worldX(),v.worldY(),v.worldZ());
                float height=1.501F+FennecRenderer.sinkFor(state.atDen)-pose.pose().transformPosition(corner).y;
                highest[0]=Math.max(highest[0],height);
            }
        });
        return highest[0];
    }

    @Test void eachEarCanRiseAboveSandOnEitherSleepingSide() {
        for(float side:new float[]{.25F,.75F}) for(String ear:new String[]{"ear_l","ear_r"}) {
            FennecRenderer.fill(state,false,true,false,0,false,false,true,0,0,0,true,side);
            model.setupAnim(state);
            float rest=top(ear);
            float last=rest;
            for(int i=1;i<=16;i++) {
                state.denLeft=(ear.equals("ear_l")?1F:.32F)*i/16;
                state.denRight=(ear.equals("ear_r")?1F:.32F)*i/16;
                model.setupAnim(state);
                float now=top(ear);
                assertTrue(Math.abs(now-last)<.04F);
                last=now;
            }
            System.out.println("fennec: "+ear+" side "+side+" rest "+rest+" alert "+last);
            assertTrue(last>rest+.1F&&last>.2F&&last<FennecRenderer.DRAWN_TOP);
        }
    }

    @Test void kitAndOrdinaryRestIgnoreDenWarning() {
        for(boolean den:new boolean[]{true,false}) {
            FennecRenderer.fill(state,false,true,false,0,false,false,true,0,0,0,den,.25F);
            state.isBaby=den;
            model.setupAnim(state);
            float rest=top("ear_l");
            state.denLeft=1;
            model.setupAnim(state);
            assertEquals(rest,top("ear_l"),1e-5F);
        }
    }
}
