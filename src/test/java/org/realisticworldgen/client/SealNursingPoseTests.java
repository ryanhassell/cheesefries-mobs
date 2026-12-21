package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.GreySeal;
import static org.junit.jupiter.api.Assertions.*;

class SealNursingPoseTests {
    @org.junit.jupiter.api.BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void pupMuzzleReachesTheCowAcrossTwoNursingCycles() {
        var pose=GreySealRenderState.poseOf(GreySeal.Work.NURSE,false,false);
        assertEquals(GreySealRenderState.Pose.NURSE,pose);
        var cow=new GreySealModel(GreySealModel.createBodyLayer().bakeRoot());
        var pup=new GreySealModel(GreySealModel.createPupLayer().bakeRoot());
        var stack=new PoseStack();
        var point=new Vector3f();
        for(int t=0;t<96;t++) {
            cow.pose(pose,0,t,.1F,false);
            pup.pose(pose,0,t,.6F,true);
            assertTrue(cow.root().getChild("torso").getChild("head").xRot>0);
            assertTrue(pup.root().getChild("torso").getChild("head").xRot<0);
            double[] span={0,0};
            cow.root().visit(stack,(p,path,index,cube)->{
                if(!path.endsWith("/torso"))return;
                for(var face:cube.polygons)for(var v:face.vertices()) {
                    p.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                    span[0]=Math.max(span[0],Math.abs(point.x)*GreySeal.COW_SCALE);
                }
            });
            pup.root().visit(stack,(p,path,index,cube)->{
                if(!path.endsWith("/muzzle"))return;
                for(var face:cube.polygons)for(var v:face.vertices()) {
                    p.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                    span[1]=Math.max(span[1],-point.z);
                }
            });
            assertEquals(.88,span[0]+span[1],.04);
        }
    }
}
