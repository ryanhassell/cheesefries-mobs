package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Elephant;

import static org.junit.jupiter.api.Assertions.*;

class ElephantSeepPoseTests {
    @Test void theWholeDipFitsOneOpeningAndEndsWithTheOriginalCurl() {
        var root=ElephantModel.createBodyLayer().bakeRoot();
        var model=new ElephantModel(root);
        var s=new ElephantRenderState();
        s.pose=ElephantRenderState.Pose.DRINK;
        for(float reach:new float[]{39,42,45.25F,48,50.6F,51.5F}) {
            s.drawReach=reach;
            Vector3f last=null;
            for(int step=0;step<=Elephant.DRAW_TICKS*4;step++) {
                s.ageInTicks=step*.25F;
                s.draw=ElephantRenderState.drawAmount(s.ageInTicks);
                model.setupAnim(s);
                var stack=new PoseStack();
                var part=root;
                for(String joint:new String[]{"head","tr1","tr2","tr3"}) {
                    part=part.getChild(joint);
                    part.translateAndRotate(stack);
                }
                var tip=stack.last().pose().transformPosition(new Vector3f(0,9F/16,0)).mul(16);
                if(last!=null)assertTrue(tip.distance(last)<3,"trunk jumped "+tip.distance(last));
                last=tip;
                if(step==0||step==144)assertEquals(0,s.draw);
                if(step>=60&&step<=84) {
                    assertEquals(26,tip.y,.02);
                    assertEquals(-reach,tip.z,.02);
                }
                root.visit(new PoseStack(),(pose,path,index,cube)->{
                    if(!path.contains("/tr"))return;
                    for(var face:cube.polygons) {
                        var v=face.vertices();
                        for(int i=0;i<v.length;i++) {
                            var a=v[i];
                            var b=v[(i+1)%v.length];
                            var p=pose.pose().transformPosition(a.worldX(),a.worldY(),a.worldZ(),new Vector3f()).mul(16);
                            if(p.y<23.84F) {
                                var end=pose.pose().transformPosition(b.worldX(),b.worldY(),b.worldZ(),new Vector3f()).mul(16);
                                if(end.y<=23.84F)continue;
                                p.lerp(end,(23.84F-p.y)/(end.y-p.y));
                            }
                            // Include edges crossing grade. Any bearing and even a bull must clear the bank.
                            assertTrue(Math.hypot(p.z+reach,p.x)*Elephant.BULL_SCALE<8,"clipped bank "+p);
                        }
                    }
                });
            }
        }
    }

    @Test void calfNeverUsesAdultDrawEvenWhenStateIsReused() {
        var root=ElephantModel.createCalfLayer().bakeRoot();
        var model=new ElephantModel(root);
        var s=new ElephantRenderState();
        s.pose=ElephantRenderState.Pose.DRINK;
        s.isBaby=true;
        model.setupAnim(s);
        var link=root.getChild("head").getChild("tr1");
        var held=link.xRot;
        s.draw=1;s.drawReach=48;
        model.setupAnim(s);
        assertEquals(held,link.xRot);
    }
}
