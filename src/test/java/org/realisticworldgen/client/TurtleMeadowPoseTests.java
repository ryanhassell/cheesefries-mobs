package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TurtleMeadowPoseTests {
    private final PaintedTurtleModel model=new PaintedTurtleModel(PaintedTurtleModel.createBodyLayer().bakeRoot());
    private final PaintedTurtleRenderState state=new PaintedTurtleRenderState();

    private Vector3f beak(float pull) {
        state.tug=pull;
        model.setupAnim(state);
        var pose=new PoseStack();
        model.all.translateAndRotate(pose);
        model.body.translateAndRotate(pose);
        model.neck.translateAndRotate(pose);
        model.head.translateAndRotate(pose);
        var out=pose.last().pose().transformPosition(0,1.5F/16,-3F/16,new Vector3f());
        return new Vector3f(out.x,1.5F-out.y,-out.z);
    }

    @Test void theTurtleTugsUpAndAcrossWithoutMovingItsShellOrDiggingIntoTheBed() {
        PaintedTurtleRenderer.fill(state,0,0,1,.5F,.37F);
        for(int age=0;age<180;age++) {
            state.ageInTicks=age;
            var rest=beak(0);
            var shell=model.body.xRot;
            var a=beak(1);
            var b=beak(-1);
            assertTrue(rest.y>0);
            assertTrue(a.y>rest.y+.08&&b.y>rest.y+.08);
            assertTrue(Math.abs(a.x-b.x)>.16&&a.x*b.x<0);
            assertTrue(Math.abs(a.z-.68)<.055&&Math.abs(b.z-.68)<.055);
            assertEquals(shell,model.body.xRot);
            assertEquals(1,model.neck.zScale*model.head.zScale,.00001);
            assertEquals(rest,beak(0));
        }
    }

    @Test void oldTugsCannotBendABaskingOrSlidingNeck() {
        for(float slide:new float[]{0,.25F,.8F,1F}) {
            PaintedTurtleRenderer.fill(state,slide==0?1:0,slide,1,.5F,.37F);
            assertEquals(0,state.tug);
            assertEquals(beak(0),beak(1));
        }
    }
}
