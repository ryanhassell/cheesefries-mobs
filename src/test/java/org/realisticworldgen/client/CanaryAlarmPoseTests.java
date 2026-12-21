package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CanaryAlarmPoseTests {
    private static Vector3f head(ModelPart root) {
        var pose=new PoseStack();
        var part=root;
        for(String name:new String[]{"r","body","neck0","head"}) {
            part=part.getChild(name);
            part.translateAndRotate(pose);
        }
        return pose.last().pose().transformPosition(0,0,0,new Vector3f()).mul(16);
    }

    private static void grounded(ModelPart root) {
        var p=new Vector3f();
        int[] feet={0};
        root.visit(new PoseStack(),(pose,path,index,cube)->{
            float low=-100;
            for(var face:cube.polygons) for(var v:face.vertices()) {
                pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),p).mul(16);
                low=Math.max(low,p.y);
            }
            assertTrue(low<24.06F,path+" below floor "+low);
            if(path.endsWith("/foot_right")||path.endsWith("/foot_left")) {
                assertEquals(24,low,.05F);
                feet[0]++;
            }
        });
        assertEquals(2,feet[0]);
    }

    @Test void chickTucksHeadAndFoldsLegsWithoutLosingContact() {
        var root=CanaryModel.createChickLayer().bakeRoot();
        var model=new CanaryModel(root,true);
        var s=new CanaryRenderState();
        s.isBaby=true;
        for(float own:new float[]{0,.35F,.8F}) {
            s.individual=own;
            s.duck=0;
            model.setupAnim(s);
            var rest=head(root);
            for(int i=0;i<=80;i++) {
                s.ageInTicks=i;
                s.duck=Math.clamp(Math.min(i*.25F,(80-i)*.1F),0,1);
                model.setupAnim(s);
                grounded(root);
                if(s.duck==1) {
                    var tucked=head(root);
                    assertTrue(tucked.y>rest.y+.65F);
                    assertTrue(tucked.z>rest.z+.22F);
                }
            }
            assertEquals(rest.y,head(root).y,.07F);
        }
    }

    @Test void answeringChickLiftsItsHeadWithoutLeavingTheGround() {
        var root=CanaryModel.createChickLayer().bakeRoot();
        var model=new CanaryModel(root,true);
        var s=new CanaryRenderState();
        s.isBaby=true;
        for(float own:new float[]{0,.35F,.8F}) {
            s.individual=own;
            for(int i=0;i<=40;i++) {
                s.ageInTicks=i*3;
                s.sing=0;
                model.setupAnim(s);
                var rest=head(root);
                s.sing=Math.min(i,40-i)/20F;
                model.setupAnim(s);
                grounded(root);
                if(s.sing==1) assertTrue(head(root).y<rest.y-.33F);
            }
        }
    }

    @Test void alarmOverridesBeggingAndWalkingOnlyForGroundedChicks() {
        for(boolean young:new boolean[]{false,true}) for(float fly:new float[]{0,1}) {
            var root=(young?CanaryModel.createChickLayer():CanaryModel.createBodyLayer()).bakeRoot();
            var model=new CanaryModel(root,young);
            var s=new CanaryRenderState();
            s.isBaby=young;
            s.fly=fly;
            s.walkAnimationPos=.8F;
            s.walkAnimationSpeed=.35F;
            s.beg=1;
            model.setupAnim(s);
            var initial=head(root);
            s.duck=1;
            model.setupAnim(s);
            if(young&&fly==0) {
                var tucked=head(root);
                assertTrue(tucked.y>initial.y+1);
                s.walkAnimationSpeed=0;
                s.beg=0;
                model.setupAnim(s);
                assertEquals(0,tucked.distance(head(root)),1e-5);
            } else assertEquals(0,initial.distance(head(root)),1e-5);
        }
    }
}
