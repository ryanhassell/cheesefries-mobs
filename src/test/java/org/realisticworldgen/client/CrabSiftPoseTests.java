package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CrabSiftPoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final ModelPart root=CrabModel.createBodyLayer().bakeRoot();
    private final CrabModel model=new CrabModel(root);
    private final CrabRenderState state=new CrabRenderState();
    private final ModelPart body=root.getChild("body");
    private final ModelPart arm=body.getChild("arm_left");
    private final ModelPart hand=arm.getChild("hand");

    private void pose(float time) {
        state.siftTime=time;
        model.setupAnim(state);
    }

    @Test void reachTouchesTheSampledPatchAndNeverPassesThroughTheSandOrOtherClaw() {
        for(int i=0;i<12;i++)for(int frame=0;frame<=72;frame++) {
            float time=frame*.5F;
            state.individual=i*.173F%1;
            state.ageInTicks=i*38+time;
            pose(time);
            float[] bounds={0,-1,1,0,0,0};
            root.visit(new PoseStack(),(matrix,path,index,cube)->{
                if(!path.contains("arm_"))return;
                for(var face:cube.polygons)for(var v:face.vertices()) {
                    var p=matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                    if(path.contains("arm_right")) {
                        bounds[2]=Math.min(bounds[2],p.x);
                        continue;
                    }
                    if(p.y>bounds[0]) {
                        bounds[0]=p.y;
                        bounds[3]=p.x;
                        bounds[4]=p.z;
                    }
                    bounds[1]=Math.max(bounds[1],p.x);
                    bounds[5]=Math.max(bounds[5],(float)Math.hypot(p.x,p.z));
                }
            });
            assertTrue(bounds[0]<=1.5F,"cutter went through the sand");
            assertTrue(bounds[1]<bounds[2],"claws crossed");
            assertTrue(bounds[5]<.55,"claw left the checked space");
            if(time>=9&&time<=13) {
                assertEquals(1.5F,bounds[0],.01F);
                assertEquals(-.21F,bounds[3],.01F);
                assertEquals(-.31F,bounds[4],.01F);
            }
        }
    }

    private float distanceToMouth() {
        var stack=new PoseStack();
        body.translateAndRotate(stack);
        stack.pushPose();
        var brow=body.getChild("brow");
        brow.translateAndRotate(stack);
        brow.getChild("mouth").translateAndRotate(stack);
        var mouth=stack.last().pose().transformPosition(-1F/16,.5F/16,-1F/16,new Vector3f());
        stack.popPose();
        arm.translateAndRotate(stack);
        hand.translateAndRotate(stack);
        return mouth.distance(stack.last().pose().transformPosition(-3F/16,0,0,new Vector3f()))*16;
    }

    @Test void theFingerClosesBeforeTheLiftAndReopensAtTheMouth() {
        for(int i=0;i<48;i++) {
            state.ageInTicks=i*6.78F;
            state.individual=i*.163F%1;
            pose(9);
            float open=hand.getChild("finger").zRot;
            pose(13);
            assertTrue(hand.getChild("finger").zRot<open-.5F);
            float low=distanceToMouth();
            pose(23);
            assertTrue(distanceToMouth()<1.2F&&distanceToMouth()<low-.65F,()->low+" to "+distanceToMouth());
            assertTrue(hand.getChild("finger").zRot<open-.5F);
            pose(27);
            assertEquals(open,hand.getChild("finger").zRot,.0001F);
        }
    }

    @Test void walkingAlarmThreatAndBurialOverrideAnyRemainingSiftTime() {
        for(int i=0;i<4;i++) {
            state.walkAnimationSpeed=i==0?.2F:0;
            state.alarm=i==1?.1F:0;
            state.threat=i==2?.14F:0;
            state.buried=i==3?.06F:0;
            pose(0);
            float normal=distanceToMouth();
            float normalArm=arm.xRot;
            pose(12);
            assertEquals(normal,distanceToMouth());
            assertEquals(normalArm,arm.xRot);
        }
    }
}
