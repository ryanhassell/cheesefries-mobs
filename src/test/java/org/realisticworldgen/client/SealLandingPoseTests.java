package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.GreySeal;
import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.client.GreySealRenderState.Pose;

class SealLandingPoseTests {
    @Test void dryRestLiftsTheHeadAndFlippersOfBothRigs() {
        assertEquals(Pose.HAUL,GreySealRenderState.poseOf(GreySeal.Work.HAUL,false,false));
        assertEquals(Pose.SWIM,GreySealRenderState.poseOf(GreySeal.Work.SWIM,true,true));
        assertEquals(Pose.FLEE,GreySealRenderState.poseOf(GreySeal.Work.FLEE,true,true));
        for(boolean pup:new boolean[]{false,true}) {
            var root=(pup?GreySealModel.createPupLayer():GreySealModel.createBodyLayer()).bakeRoot();
            var model=new GreySealModel(root);
            var torso=root.getChild("torso");
            var head=torso.getChild("head");
            var hind=torso.getChild("hind");
            var left=hind.getChild("hf_l");
            var right=hind.getChild("hf_r");
            for(int age=0;age<80;age++) {
                model.pose(Pose.HAUL,age/80F,age,.25F,pup);
                assertTrue(head.xRot<head.getInitialPose().xRot()-.2F);
                assertTrue(left.xRot>left.getInitialPose().xRot()+.2F);
                assertTrue(right.xRot>right.getInitialPose().xRot()+.2F);
                model.pose(Pose.SWIM,age/40F,age,.25F,pup);
                assertEquals(head.getInitialPose().xRot(),head.xRot,.001F);
                assertEquals(left.getInitialPose().xRot(),left.xRot,.001F);
            }
        }
    }
}
