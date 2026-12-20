package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.WildBoar;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.client.WildBoarRenderState.Pose;

class WildBoarRubPoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void aShoulderWorksAlongTheBarkWithoutPushingThroughIt() {
        var model=new WildBoarModel(WildBoarModel.createAdultLayer().bakeRoot());
        var s=new WildBoarRenderState();
        var pose=new PoseStack();
        var point=new Vector3f();
        for(float scale:new float[]{1,WildBoar.SOW_SCALE}) {
            s.from=s.pose=Pose.RUB;
            s.male=scale==1;
            float bark=WildBoar.WIDE*scale/2,low=1,high=0;
            for(int i=0;i<80;i++) {
                s.ageInTicks=i*.25F;
                model.setupAnim(s);
                float[] shoulder={0,0,0};
                model.root().visit(pose,(transform,path,index,cube)->{
                    for(var face:cube.polygons) for(var v:face.vertices()) {
                        transform.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point).mul(scale);
                        assertTrue(point.x<=bark,"geometry through trunk");
                        if(path.equals("/forebody")&&point.x>shoulder[0]) {
                            shoulder[0]=point.x;
                            shoulder[1]=point.y;
                            shoulder[2]=point.z;
                        }
                    }
                });
                assertTrue(bark-shoulder[0]<.026F,"shoulder too far from bark");
                assertTrue(Math.abs(-.22F-shoulder[2])<.35F,"contact inside the trunk face");
                low=Math.min(low,shoulder[1]);
                high=Math.max(high,shoulder[1]);
            }
            assertTrue(high-low>.08F,"visible up and down stroke");
        }
    }

    @Test void groundedHipsAndHoovesDuringContactAndAlarm() {
        var model=new WildBoarModel(WildBoarModel.createAdultLayer().bakeRoot());
        var s=new WildBoarRenderState();
        var stack=new PoseStack();
        var point=new Vector3f();
        for(Pose end:new Pose[]{Pose.RUB,Pose.ALARM,Pose.IDLE}) for(int step=0;step<=12;step++) for(int i=0;i<20;i++) {
            s.from=end==Pose.RUB?Pose.IDLE:Pose.RUB;
            s.pose=end;
            s.blend=step/12F;
            s.ageInTicks=i;
            model.setupAnim(s);
            model.root().visit(stack,(matrix,path,index,cube)->{
                float bottom=-100;
                for(var face:cube.polygons) for(var v:face.vertices()) {
                    matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                    bottom=Math.max(bottom,16*point.y);
                }
                assertTrue(bottom<=24.001F,path);
                if(path.startsWith("/leg_")) assertEquals(24F,bottom,.001F,path);
                if(path.equals("/forebody")||path.equals("/hindquarter")) {
                    for(var foot:path.equals("/forebody")?new String[]{"leg_fl","leg_fr"}:new String[]{"leg_hl","leg_hr"}) {
                        var leg=model.root().getChild(foot);
                        point.set(leg.x,leg.y,leg.z).div(16F);
                        new Matrix4f(matrix.pose()).invert().transformPosition(point).mul(16);
                        assertTrue(point.x>cube.minX&&point.x<cube.maxX&&point.y>cube.minY&&point.y<cube.maxY
                                &&point.z>cube.minZ&&point.z<cube.maxZ,"detached hip");
                    }
                }
            });
        }
    }
}
