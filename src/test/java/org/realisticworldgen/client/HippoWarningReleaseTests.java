package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.HippoRenderState.Pose;
import org.realisticworldgen.fabric.fauna.Hippo;
import org.realisticworldgen.fabric.fauna.HippoWarnGoal;

import static org.junit.jupiter.api.Assertions.*;

class HippoWarningReleaseTests {
    @Test void crossingTheWarningRadiusClosesTheJawWithoutDroppingTheHeadInOneFrame() {
        var round=new HippoWarnGoal.Round(false);
        round.begin(false);
        for(int t=0;t<20;t++)
            assertEquals(HippoWarnGoal.Step.TELL,round.tick(HippoWarnGoal.warns(true,5.9),false,0,5.9,2));
        int last=round.tell().sync();
        var model=new HippoModel(HippoModel.adult().bakeRoot());
        var s=new HippoRenderState();
        s.pose=Pose.YAWN;
        s.tell=HippoRenderState.smoothTell(Hippo.Work.YAWN,last,1);
        s.waterline=.9F;
        s.ageInTicks=211;
        model.setupAnim(s);
        var head=model.root().getChild("head");
        var jaw=head.getChild("jaw");
        float pitch=head.xRot,y=head.y,angle=jaw.xRot;
        assertEquals(1.66F,angle,1e-6F);
        assertEquals(HippoWarnGoal.Step.STOP,round.tick(HippoWarnGoal.warns(true,6.1),false,0,6.1,2));
        s.pose=Pose.SUBMERGE;
        s.tell=HippoRenderState.smoothTell(Hippo.Work.SUBMERGE,round.tell().sync(),0);
        for(int i=0;i<=24;i++) {
            s.ageInTicks=211+i/3F;
            s.releaseWarning(last,1+i/3,(i%3)/3F);
            model.setupAnim(s);
            assertEquals(0,s.tell);
            assertTrue(jaw.xRot<=angle+1e-6F);
            assertEquals(angle,jaw.xRot,i==0?1e-6F:.12F);
            assertEquals(pitch,head.xRot,i==0?1e-6F:.06F);
            assertEquals(y,head.y,i==0?1e-6F:.25F);
            pitch=head.xRot;y=head.y;angle=jaw.xRot;
        }
        assertEquals(0,s.warningWeight);
        assertEquals(0,jaw.xRot);
    }

    @Test void partialTicksAndEarlyStopsCannotLeakIntoAnotherPose() {
        var s=new HippoRenderState();
        s.pose=Pose.SUBMERGE;
        for(int end:new int[]{2,8,21,37,39}) {
            s.releaseWarning(end,0,.75F);
            assertEquals(1,s.warningWeight);
            s.releaseWarning(end,1,1);
            float weight=s.warningWeight;
            s.releaseWarning(end,2,0);
            assertEquals(weight,s.warningWeight);
            s.releaseWarning(end,1+Math.min(end,40-end),0);
            assertEquals(0,s.warningWeight);
        }
        for(int end:new int[]{0,HippoWarnGoal.YAWN_TICKS}) {
            s.releaseWarning(21,1,0);
            s.releaseWarning(end,1,0);
            assertEquals(0,s.warningWeight);
        }
        for(var pose:new Pose[]{Pose.YAWN,Pose.CHARGE,Pose.SLEEP}) {
            s.pose=pose;
            s.releaseWarning(21,1,0);
            assertEquals(0,s.warningWeight);
        }
        s.isBaby=true;
        s.pose=Pose.SUBMERGE;
        s.releaseWarning(21,1,0);
        assertEquals(0,s.warningWeight);
    }
}
