package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.mob.Gait;
import org.realisticworldgen.fabric.fauna.Fennec;

import static org.junit.jupiter.api.Assertions.*;

class FennecRestTests {
    private static final float EPS=.0001F;

    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void sleepingAndFoldingStayAboveTheFloorWithPawsPlanted() {
        var model=new FennecModel(FennecModel.createBodyLayer().bakeRoot());
        var s=new FennecRenderState();
        for(boolean kit:new boolean[]{false,true}) for(float side:new float[]{.25F,.75F})
            for(float ticks:new float[]{0F,(float)Math.PI/.14F}) for(float ears:new float[]{0F,1F})
                for(float sleep:new float[]{1F,.75F,.5F,.25F}) {
                    FennecRenderer.fill(s,false,true,false,0,false,false,true,0,0,ears,false,side);
                    s.isBaby=kit;
                    s.sleep=sleep;
                    s.ageInTicks=ticks;
                    model.setupAnim(s);
                    var body=model.root().getChild("r").getChild("body");
                    model.root().visit(new PoseStack(),(pose,path,index,cube)->{
                        float bottom=Float.NEGATIVE_INFINITY;
                        for(var face:cube.polygons) for(var v:face.vertices()) {
                            var corner=new Vector3f(v.worldX(),v.worldY(),v.worldZ());
                            bottom=Math.max(bottom,pose.pose().transformPosition(corner).y*16F);
                        }
                        assertTrue(bottom<=Gait.GROUND+EPS,path+" bottom "+bottom+" at sleep "+sleep+", kit="+kit);
                        if(path.contains("/leg")) assertEquals(Gait.GROUND,bottom,EPS,path);
                        if(sleep==1F&&path.contains("/haunch")) assertEquals(Gait.GROUND,bottom,.15F,path);
                    });
                    for(int i=0;i<4;i++) {
                        var leg=body.getChild("leg"+i);
                        // The hip must remain embedded in the torso and, at the rear, in the rolled thigh.
                        var pivot=new Vector3f(leg.x,leg.y,leg.z).div(FennecModel.K);
                        assertTrue(Math.abs(pivot.x)<2.5F&&Math.abs(pivot.y)<2F&&Math.abs(pivot.z)<3.5F);
                        if(i>=2) assertInsideHaunch(body.getChild(i==2?"haunch_l":"haunch_r"),pivot);
                    }
                }
    }

    private static void assertInsideHaunch(ModelPart haunch,Vector3f pivot) {
        var transform=new PoseStack();
        haunch.translateAndRotate(transform);
        transform.last().pose().invert().transformPosition(pivot.mul(FennecModel.K/16F)).mul(16F/FennecModel.K);
        assertTrue(Math.abs(pivot.x)<1F&&pivot.y>-1F&&pivot.y<3F&&pivot.z>-1F&&pivot.z<3F,pivot.toString());
    }

    @Test void onlyTheRendererSinksASleepingFoxAtItsDen() {
        var model=new FennecModel(FennecModel.createBodyLayer().bakeRoot());
        var s=new FennecRenderState();
        for(boolean den:new boolean[]{false,true}) {
            FennecRenderer.fill(s,false,true,false,0,false,false,true,0,0,0,den,.25F);
            model.setupAnim(s);
            float[] bottom={0};
            model.root().getExtentsForGui(new PoseStack(),v->bottom[0]=Math.max(bottom[0],v.y()*16));
            assertEquals(Gait.GROUND,bottom[0],EPS);
            assertEquals(den?-Fennec.SINK:0,FennecRenderer.sinkFor(s.atDen),1e-6);
        }
    }
}
