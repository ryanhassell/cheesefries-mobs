package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.OpossumLitter;

import static org.junit.jupiter.api.Assertions.*;

class OpossumLitterPoseTests {
    @Test void bothStrokesClearTheGroundAndTheNoseFollowsTheLeaves() {
        var model=new OpossumRenderer.Model(OpossumRenderer.Model.layer().bakeRoot());
        var s=new OpossumRenderer.State();
        for(int side:new int[]{-1,1}) {
            s.xRot=side*24;
            s.yRot=side*35;
            Vector3f last=null;
            for(int i=0;i<=OpossumLitter.DURATION*4;i++) {
                float t=i*.25F;
                s.ageInTicks=81+t;
                s.litter=t;
                model.setupAnim(s);
                float[] low={0,0,0,0,0};
                model.body.visit(new PoseStack(),(pose,path,index,cube)->{
                    int part=switch(path) {
                        case "/paw_r"->1;
                        case "/paw_l"->2;
                        case "/foot_r","/foot_l"->3;
                        case "/head/bridge/nose"->4;
                        default->0;
                    };
                    for(var face:cube.polygons)for(var vertex:face.vertices()) {
                        var p=pose.pose().transformPosition(new Vector3f(vertex.worldX(),vertex.worldY(),vertex.worldZ())).mul(16);
                        low[part]=Math.max(low[part],p.y);
                        assertTrue(p.y<=24.002F,()->path+" below floor at "+t);
                    }
                });
                assertEquals(24,low[3],.002);
                assertEquals(24,Math.max(low[1],low[2]),.002);
                var stack=new PoseStack();
                model.body.translateAndRotate(stack);
                model.head.translateAndRotate(stack);
                model.bridge.translateAndRotate(stack);
                model.nose.translateAndRotate(stack);
                var tip=stack.last().pose().transformPosition(new Vector3f(0,1.2F/16,-3F/16)).mul(16);
                if(last!=null)assertTrue(tip.distance(last)<.6F,"jump at "+t);
                last=tip;
                if(t==12||t==27)assertTrue(low[t==12?1:2]<23);
                if(t==OpossumLitter.FIRST||t==OpossumLitter.SECOND) {
                    int paw=t==OpossumLitter.FIRST?0:1;
                    assertEquals(24,low[paw+1],.002);
                    assertTrue(model.legs[paw].z<-5.5F);
                    assertEquals(-4.1F,model.legs[1-paw].z,.001);
                }
                if(t==21||t==36) {
                    assertTrue(low[4]>23.45F);
                    assertEquals(.73F,-tip.z/16,.01);
                    assertEquals(0,tip.x,.12);
                }
            }
        }
    }

    @Test void aRideARollOrAYoungAnimalSuppressesTheSearchEvenWithStaleTiming() {
        var model=new OpossumRenderer.Model(OpossumRenderer.Model.layer().bakeRoot());
        for(int i=0;i<3;i++) {
            var s=new OpossumRenderer.State();
            s.isBaby=i==0;
            s.riding=i==1;
            s.roll=i==2?.3F:0;
            s.walkAnimationSpeed=.7F;
            s.ageInTicks=44;
            model.setupAnim(s);
            float pitch=model.head.xRot,pawY=model.legs[0].y,pawZ=model.legs[0].z;
            s.litter=12;
            model.setupAnim(s);
            assertEquals(pitch,model.head.xRot);
            assertEquals(pawY,model.legs[0].y);
            assertEquals(pawZ,model.legs[0].z);
        }
    }
}
