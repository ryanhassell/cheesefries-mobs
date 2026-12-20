package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.Narwhal;
import org.realisticworldgen.fabric.fauna.MantaRay;

import static org.junit.jupiter.api.Assertions.*;

class MarineVisibilityTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static void check(ModelPart root,float size,AABB box) {
        var p=new Vector3f();
        root.visit(new PoseStack(),(pose,path,id,cube)->{
            for(var face:cube.polygons) for(var v:face.vertices()) {
                pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),p);
                // At any yaw, the full radial reach can project onto either horizontal axis.
                assertTrue(box.contains(Math.hypot(p.x,p.z)*size,(1.501-p.y)*size,0),()->path+" at "+p);
            }
        });
    }

    @Test void mantaWingsAndWhipRemainVisibleThroughFlips() {
        for(boolean pup:new boolean[]{false,true}) {
            var root=(pup?MantaRayModel.createPupLayer():MantaRayModel.createBodyLayer()).bakeRoot();
            var model=new MantaRayModel(root);
            var s=new MantaRayRenderState();
            s.pup=s.isBaby=pup;
            for(float attr:new float[]{.57F,1F,1.5F}) {
                float size=MantaRayRenderer.renderScale(pup,attr);
                assertEquals(attr*(pup?MantaRay.PUP_SCALE:1),size,.0001);
                double r=attr*(pup?MantaRay.PUP_WIDE:MantaRay.WIDE)/2;
                double h=attr*(pup?MantaRay.PUP_TALL:MantaRay.TALL);
                var bounds=MantaRayRenderer.visibleBounds(new AABB(-r,0,-r,r,h,r),size);
                for(var state:MantaRay.State.values()) for(int t=0;t<=40;t++) {
                    s.state=state;
                    s.beat=t/18F;
                    s.stateAge=s.ageInTicks=t;
                    model.setupAnim(s);
                    check(root,size,bounds);
                }
            }
        }
    }

    @Test void narwhalTuskAndFlukesStayVisibleThroughTheBreathingPose() {
        var root=NarwhalModel.createBodyLayer().bakeRoot();
        var model=new NarwhalModel(root);
        var s=new NarwhalRenderState();
        s.tusked=true;
        for(float size:new float[]{.57F,1F,1.5F}) {
            double r=.55*size;
            var bounds=NarwhalRenderer.visibleBounds(new AABB(-r,0,-r,r,.9*size,r),size);
            for(var work:Narwhal.Work.values()) for(int i=0;i<=32;i++) {
                s.work=work;
                s.ageInTicks=i*2;
                s.up=work==Narwhal.Work.BREATHE?1:work==Narwhal.Work.RISE?i/32F:0;
                s.sweep=work==Narwhal.Work.STUN||work==Narwhal.Work.SPAR?1:0;
                model.setupAnim(s);
                check(root,size,bounds);
            }
        }
    }

    @Test void breathingTransitionCannotResetAnOlderNarwhalsStroke() {
        var root=NarwhalModel.createBodyLayer().bakeRoot();
        var model=new NarwhalModel(root);
        var s=new NarwhalRenderState();
        var body=root.getChild("body");
        var flukes=body.getChild("mid").getChild("stock").getChild("flukes");
        for(int age:new int[]{0,1200,24000,120000}) {
            s.work=Narwhal.Work.BREATHE;
            float angle=0,depth=0;
            for(int i=0;i<=160;i++) {
                s.ageInTicks=age+i/10F;
                s.up=i*.006F; // 0.06 per tick from Narwhal.ease
                model.setupAnim(s);
                if(i>0) {
                    assertEquals(angle,flukes.xRot,.006F,"tail at age "+age);
                    assertEquals(depth,body.yScale,.002F,"breath at age "+age);
                }
                angle=flukes.xRot;
                depth=body.yScale;
            }
        }
    }
}
