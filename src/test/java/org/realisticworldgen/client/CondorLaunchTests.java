package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelPart;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.CondorRenderState.Pose;
import org.realisticworldgen.fabric.bird.BirdFlight.Phase;
import org.realisticworldgen.fabric.bird.BirdMotion;
import org.realisticworldgen.fabric.fauna.Condor.Work;
import org.realisticworldgen.fabric.fauna.PerchBird.Act;
import org.realisticworldgen.fabric.mob.MobBehaviour.Doing;

import static org.junit.jupiter.api.Assertions.*;

class CondorLaunchTests {
    private final ModelPart root=CondorModel.createBodyLayer().bakeRoot();
    private final ModelPart body=root.getChild("body");
    private final CondorModel model=new CondorModel(root);
    private final CondorRenderState state=new CondorRenderState();

    private float[] pose(Work work,Phase phase,float launch,float bank) {
        CondorRenderer.fill(state,work,phase,launch,0,false,Act.NONE,0,0,Doing.IDLE,0,bank,.4F);
        model.setupAnim(state);
        var joints=root.getAllParts();
        float[] out=new float[joints.size()*9];
        int i=0;
        for(var p:joints) {
            out[i++]=p.x;out[i++]=p.y;out[i++]=p.z;
            out[i++]=p.xRot;out[i++]=p.yRot;out[i++]=p.zRot;
            out[i++]=p.xScale;out[i++]=p.yScale;out[i++]=p.zScale;
        }
        return out;
    }

    @Test void ledgeLaunchFlowsFromRaisedWingsIntoTheFirstDownstroke() {
        var motion=new BirdMotion();
        motion.tick(false,true,Phase.GROUNDED);
        for(int i=0;i<6;i++)motion.tick(true,false,Phase.CLIMB);
        assertTrue(motion.launchO<.3F&&motion.launch>.3F);
        for(boolean baby:new boolean[]{false,true}) {
            state.isBaby=baby;
            var raised=pose(Work.TAKE_OFF,Phase.CLIMB,.3F,0);
            assertEquals(Pose.TAKE_OFF,state.pose);
            assertArrayEquals(raised,pose(Work.TAKE_OFF,Phase.CLIMB,Math.nextUp(.3F),0),.0001F);
            float last=-.9F;
            for(int i=0;i<=68;i++) {
                pose(Work.TAKE_OFF,Phase.CLIMB,.30F+.005F*i,0);
                float r=body.getChild("wing_right").getChild("arm_right").zRot;
                float l=body.getChild("wing_left").getChild("arm_left").zRot;
                assertEquals(-r,l,.0001F);
                assertTrue(r>=last-.0001F&&r-last<.045F);
                last=r;
            }
            assertTrue(last>.44F);
        }
    }

    @Test void aSoaringDecisionCanSkipTheRestOfTakeoff() {
        for(boolean baby:new boolean[]{false,true})for(float bank:new float[]{-.5F,0,.5F}) {
            state.isBaby=baby;
            for(var work:new Work[]{Work.FLAP,Work.GLIDE,Work.RIDGE,Work.THERMAL}) {
                var phase=work==Work.FLAP?Phase.CLIMB:Phase.CRUISE;
                var expected=pose(work,phase,1,bank);
                pose(Work.TAKE_OFF,Phase.CLIMB,.37F,0);
                assertArrayEquals(expected,pose(work,phase,.37F,bank));
                assertEquals(work==Work.FLAP?Pose.FLAP:work==Work.GLIDE?Pose.GLIDE:Pose.SOAR,state.pose);
            }
        }
    }
}
