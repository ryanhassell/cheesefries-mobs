package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TurtleLilyPadPoseTests {
    private final PaintedTurtleModel model=new PaintedTurtleModel(PaintedTurtleModel.createBodyLayer().bakeRoot());
    private final PaintedTurtleRenderState state=new PaintedTurtleRenderState();

    private Vector3f nose(float neck,int age) {
        state.ageInTicks=age;
        PaintedTurtleRenderer.fill(state,0,0,1,neck,.37F);
        model.setupAnim(state);
        var pose=new PoseStack();
        model.all.translateAndRotate(pose);
        model.body.translateAndRotate(pose);
        model.neck.translateAndRotate(pose);
        model.head.translateAndRotate(pose);
        return pose.last().pose().transformPosition(0,-1.5F/16,-3F/16,new Vector3f());
    }

    @Test void upperLipMeetsTheNearEdgeOnlyOnExtension() {
        for(int age=0;age<180;age++) {
            var up=nose(.5F,age);
            var low=nose(0,age);
            double gap=.5+1./16+.13+up.z;
            double above=.75+(1.5-up.y)-1;
            assertTrue(Math.abs(gap)<.025,"horizontal gap "+gap);
            assertTrue(Math.abs(above)<.035,"vertical gap "+above);
            assertTrue(.5+1./16+.15+low.z>.04);
            assertTrue(.675+(1.5-low.y)<.96);
        }
    }

    @Test void extendingTheNeckKeepsTheHeadProportions() {
        for(int i=0;i<=10;i++) {
            nose(.05F*i,40);
            assertEquals(1F,model.neck.zScale*model.head.zScale,.00001F);
        }
    }

    @Test void interruptedReachReturnsToTheOriginalSwimPose() {
        var before=nose(0,4);
        nose(.5F,5);
        var after=nose(0,4);
        assertEquals(before,after);
        assertEquals(0F,state.bask);
        assertEquals(0F,state.slide);
    }
}
