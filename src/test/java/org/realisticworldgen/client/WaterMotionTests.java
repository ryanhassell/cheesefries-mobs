package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Hippo;
import org.realisticworldgen.fabric.fauna.HippoWarnGoal;
import org.realisticworldgen.client.CondorRenderState.Pose;
import static org.junit.jupiter.api.Assertions.*;

class WaterMotionTests {
    @Test void jawClockFollowsTheServerThroughBothWarnings() {
        for(boolean hit:new boolean[]{true,false}) {
            var work=hit?Hippo.Work.CHARGE_TELL:Hippo.Work.YAWN;
            var round=new HippoWarnGoal.Round(hit);
            assertEquals(HippoWarnGoal.Step.TELL,round.begin(false));
            int length=hit?20:40;
            assertEquals(length,round.tell().required());
            for(int tick=0;tick<length;tick++) {
                int sync=round.tell().sync();
                assertEquals((tick+.5F)/length,HippoRenderState.smoothTell(work,sync,.5F),1e-6);
                var result=round.tick(true,false,0,1,2);
                if(tick<length-1)assertEquals(HippoWarnGoal.Step.TELL,result);
                else assertEquals(hit?HippoWarnGoal.Step.RUSH:HippoWarnGoal.Step.STOP,result);
            }
            assertEquals(hit?HippoWarnGoal.Step.STRIKE:HippoWarnGoal.Step.STOP,round.tick(true,false,0,1,2));
            assertEquals(HippoWarnGoal.Step.STOP,round.tick(true,false,0,1,2));
        }
    }

    private final net.minecraft.client.model.geom.ModelPart root=CondorModel.createBodyLayer().bakeRoot();
    private final CondorModel model=new CondorModel(root);
    private float[] sample(Pose pose,float approach,float ground) {
        var state=new CondorRenderState();
        state.pose=pose;
        state.touchdown=approach;
        state.ground=ground;
        state.land=Math.max(0,approach-ground*1.5F);
        state.walkAnimationSpeed=.8F;
        state.walkAnimationPos=4;
        model.setupAnim(state);
        var parts=root.getAllParts();
        float[] data=new float[parts.size()*6];
        int i=0;
        for(var p:parts) {
            data[i++]=p.x;data[i++]=p.y;data[i++]=p.z;
            data[i++]=p.xRot;data[i++]=p.yRot;data[i++]=p.zRot;
        }
        return data;
    }

    @Test void touchdownFlowsIntoTheFirstStrideAndDoesNotLeakIntoTheNextBird() {
        for(var pose:new Pose[]{Pose.WALK,Pose.HOP}) for(float approach:new float[]{.3F,1F}) {
            var stride=sample(pose,approach,1);
            var contact=sample(Pose.LAND,approach,0);
            assertArrayEquals(contact,sample(pose,approach,0),1e-6F);
            assertFalse(java.util.Arrays.equals(stride,contact));
            for(int tick=1;tick<16;tick++) {
                float g=tick/16F;
                var land=sample(Pose.LAND,approach,g);
                var moving=sample(pose,approach,g);
                float blend=g*g*(3-2*g);
                for(int i=0;i<stride.length;i++)
                    assertEquals(land[i]+blend*(stride[i]-land[i]),moving[i],1e-5F,pose+" tick "+tick);
            }
            assertArrayEquals(stride,sample(pose,approach,1),1e-6F);
        }
    }
}
