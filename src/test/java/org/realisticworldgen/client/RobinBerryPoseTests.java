package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.RobinBerries;

import static org.junit.jupiter.api.Assertions.*;

class RobinBerryPoseTests {
    private final RobinModel model=new RobinModel(RobinModel.createBodyLayer().bakeRoot());
    private final RobinRenderState bird=new RobinRenderState();

    @Test void threeLevelReachesThenABillTossWithBothFeetPlanted() {
        for(int sample=0;sample<4;sample++) {
            bird.individual=sample*.24F;
            bird.yRot=sample*45-70;
            float previous=0;
            for(int i=0;i<=RobinBerries.DURATION*4;i++) {
                float t=i*.25F;
                bird.berryTicks=t;
                bird.ageInTicks=112+t;
                model.setupAnim(bird);
                float[] reach={0,0,0,0};
                model.root().visit(new PoseStack(),(pose,path,index,cube)->{
                    if(!path.endsWith("bill_upper")&&!path.endsWith("bill_lower")&&!path.contains("/foot_"))return;
                    for(var face:cube.polygons)for(var v:face.vertices()) {
                        var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ())).mul(16);
                        if(path.contains("/foot_")) {
                            int side=path.contains("foot_left")?2:3;
                            reach[side]=Math.max(reach[side],p.y);
                        } else {
                            reach[0]=Math.max(reach[0],-p.z);
                            reach[1]=Math.max(reach[1],24-p.y);
                        }
                    }
                });
                if(t>=4&&t<=27) {
                    assertEquals(24,reach[2],.002);
                    assertEquals(24,reach[3],.002);
                    assertTrue(Math.abs(previous-reach[0])<.35F,"abrupt reach at "+t);
                }
                previous=reach[0];
                if(t==4||t==12||t==RobinBerries.LAST_BITE) {
                    assertEquals(.46F,reach[0]/16,.012);
                    assertTrue(reach[1]>5&&reach[1]<6.25F);
                }
                if(t==27)assertTrue(reach[1]>8&&reach[0]<5.1F);
            }
        }
    }

    @Test void berryTimingCannotReplaceAWormAChickOrAFlightPose() {
        var body=model.root().getChild("body");
        var head=body.getChild("neck0").getChild("head");
        var bill=head.getChild("bill_upper");
        for(int i=0;i<5;i++) {
            bird.carrying=i==0;
            bird.pulling=i==1?1:0;
            bird.fly=i==2?.7F:0;
            bird.chick=i==3?1:0;
            bird.crouch=i==4?.3F:0;
            bird.berryTicks=-1;
            model.setupAnim(bird);
            float z=body.z,pitch=head.xRot,open=bill.xRot;
            boolean catchVisible=bill.getChild("grub").visible;
            bird.berryTicks=4;
            model.setupAnim(bird);
            assertEquals(z,body.z);
            assertEquals(pitch,head.xRot);
            assertEquals(open,bill.xRot);
            assertEquals(catchVisible,bill.getChild("grub").visible);
        }
    }
}
