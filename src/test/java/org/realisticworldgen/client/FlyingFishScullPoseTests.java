package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.FlyingFish;

import static org.junit.jupiter.api.Assertions.*;

class FlyingFishScullPoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final FlyingFishModel model=new FlyingFishModel(FlyingFishModel.createBodyLayer().bakeRoot());
    private final FlyingFishRenderState s=new FlyingFishRenderState();

    private PoseStack frame() {
        model.setupAnim(s);
        var stack=new PoseStack();
        FlyingFishRenderer.tilt(s,stack);
        stack.scale(-1,-1,1);
        stack.translate(0,-1.501F,0);
        model.root().getChild("body").translateAndRotate(stack);
        return stack;
    }

    private Vector3f tail(PoseStack stack) {
        var stem=model.root().getChild("body").getChild("peduncle");
        stem.translateAndRotate(stack);
        var fork=stem.getChild("caudal");
        fork.translateAndRotate(stack);
        fork.getChild("lower_lobe").translateAndRotate(stack);
        return stack.last().pose().transformPosition(0,3/16F,3/16F,new Vector3f());
    }

    @Test void risingFishPointUpAndDescendingFishPointDown() {
        s.glide=1;
        for(int i=0;i<48;i++) for(int sign:new int[]{1,-1}) {
            s.ageInTicks=i;
            s.xRot=sign*24;
            var stack=frame();
            var head=stack.last().pose().transformPosition(0,0,-.25F,new Vector3f());
            var back=stack.last().pose().transformPosition(0,0,.25F,new Vector3f());
            assertTrue(sign*(back.y-head.y)>.16);
        }
    }

    @Test void aDippedLowerLobeReachesTheContactUnderTheOpenWings() {
        s.glide=1;
        s.scull=.34F;
        for(float speed:new float[]{.26F,.29F,.32F}) for(int i=0;i<96;i++) {
            s.xRot=-(float)Math.toDegrees(Math.atan2(FlyingFish.SCULL_LIFT,speed));
            s.ageInTicks=i;
            s.individual=i/96F;
            var stack=frame();
            var tip=tail(stack);
            // The lower tip just dips below the surface on the first kick frame.
            assertTrue(tip.y+FlyingFish.SCULL_GAP<=0&&tip.y+FlyingFish.SCULL_GAP>-.08);
            assertEquals(FlyingFish.SCULL_AFT,tip.z,.035);
            assertTrue(Math.abs(tip.x)<.1);
            var wing=model.root().getChild("body").getChild("pectoral_left");
            assertEquals(1,wing.xScale,.001);
            assertEquals(FlyingFishModel.OPEN_YAW,-wing.yRot,.001);
        }
    }

    @Test void leavingTheStrokeReturnsToTheSameGlideAndDeckFlop() {
        for(float flop:new float[]{0,1}) {
            s.flop=flop;
            s.glide=1-flop;
            s.scull=0;
            s.ageInTicks=7;
            var before=tail(frame());
            s.scull=1;
            assertTrue(tail(frame()).distance(before)>.02);
            s.scull=0;
            assertEquals(0,tail(frame()).distance(before),.0001);
        }
    }
}
