package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SeaSlugHoldfastPoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static PoseStack pose(float yaw) {
        var pose=new PoseStack();
        pose.rotateDegrees(Axis.YP,180F-yaw);
        pose.scale(-1F,-1F,1F);
        pose.translate(0F,-1.501F,0F);
        return pose;
    }

    @Test void raisedLipAndRhinophoresTurnTowardTheActualStemOnBothSides() {
        var root=SeaSlugModel.createBodyLayer().bakeRoot();
        var model=new SeaSlugModel(root);
        var body=root.getChild("body");
        var head=body.getChild("head");
        var s=new SeaSlugRenderState();
        for(int yaw=0;yaw<360;yaw+=45) for(int sign:new int[]{-1,1}) {
            SeaSlugRenderer.fill(s,1,yaw,.2F,.4F,0,0);
            s.holdfast=sign;
            model.setupAnim(s);
            var pose=pose(yaw);
            body.translateAndRotate(pose);
            assertEquals(.001F,pose.last().pose().transformPosition(0,0,0,new Vector3f()).y,.0001F);
            head.translateAndRotate(pose);
            var lateral=new Vector3f((float)Math.cos(Math.toRadians(yaw)),0,(float)Math.sin(Math.toRadians(yaw)));
            var lip=pose.last().pose().transformPosition(0,1/16F,-1/16F,new Vector3f());
            assertTrue(lip.y>.04F);
            assertTrue(sign*lip.dot(lateral)>.04F);
            var middle=new Vector3f();
            for(String name:new String[]{"horn_l","horn_r"}) {
                pose.pushPose();
                head.getChild(name).translateAndRotate(pose);
                var tip=pose.last().pose().transformPosition(0,-2/16F,0,new Vector3f());
                assertTrue(tip.y>.18F);
                middle.add(tip);
                pose.popPose();
            }
            assertTrue(sign*middle.dot(lateral)>.05F,"tip sum "+middle+" for "+sign+" yaw "+yaw);
        }
    }

    private static float low(ModelPart root) {
        float[] low={0};
        root.visit(pose(0),(pose,path,index,cube)->{
            for(var face:cube.polygons) for(var v:face.vertices()) {
                var p=pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                assertTrue(Math.hypot(p.x,p.z)<.25,()->path+" beyond the checked bed "+p);
                low[0]=Math.min(low[0],p.y);
            }
        });
        return low[0];
    }

    @Test void sweepingTheHeadNeverDigsBelowAnOrdinaryCrawlOrLeavesTheCheckedBed() {
        var root=SeaSlugModel.createBodyLayer().bakeRoot();
        var model=new SeaSlugModel(root);
        var s=new SeaSlugRenderState();
        for(int i=0;i<32;i++) {
            SeaSlugRenderer.fill(s,i%4,0,i/32F,i/11F,i%2==0?0:.003F,0);
            s.ageInTicks=27*i;
            model.setupAnim(s);
            float floor=low(root);
            for(int step=-20;step<=20;step++) {
                s.holdfast=step/20F;
                model.setupAnim(s);
                float bottom=low(root);
                assertTrue(bottom>=floor-.0001F,"step "+step+" sank to "+bottom+" from "+floor);
            }
        }
    }

    @Test void reefGrazeAndWithdrawalTakePriorityAndTheNextSlugIsUnaffected() {
        var root=SeaSlugModel.createBodyLayer().bakeRoot();
        var model=new SeaSlugModel(root);
        var head=root.getChild("body").getChild("head");
        var s=new SeaSlugRenderState();
        SeaSlugRenderer.fill(s,2,0,.2F,.6F,0,0);
        s.holdfast=-1;
        s.graze=11;
        model.setupAnim(s);
        assertTrue(head.xRot>.2F);
        s.graze=0;
        s.withdraw=1;
        model.setupAnim(s);
        assertTrue(head.getChild("horn_l").yScale<.2F);
        assertTrue(Math.abs(head.yRot)<.2F);
        SeaSlugRenderer.fill(s,0,0,0,0,.003F,0);
        model.setupAnim(s);
        assertEquals(0,s.holdfast);
        assertEquals(1,s.glide);
        assertTrue(Math.abs(head.yRot)<.3F);
    }
}
