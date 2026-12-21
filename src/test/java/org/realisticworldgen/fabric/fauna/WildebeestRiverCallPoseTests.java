package org.realisticworldgen.fabric.fauna;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.WildebeestModel;
import org.realisticworldgen.client.WildebeestRenderState;
import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.client.WildebeestRenderState.Pose;

class WildebeestRiverCallPoseTests {
    @org.junit.jupiter.api.BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }
    private record Shape(float lip,float ear,float stamp) {}

    private Shape pose(WildebeestModel model,WildebeestRenderState s,float lift) {
        s.grunt=lift;
        model.setupAnim(s);
        var rig=model.root().getChild("rig");
        var body=rig.getChild(s.isBaby?"body":"fore");
        var neck=body.getChild("neck");
        var head=neck.getChild("head");
        var muzzle=head.getChild("muzzle");
        var stack=new PoseStack();
        rig.translateAndRotate(stack);body.translateAndRotate(stack);neck.translateAndRotate(stack);
        head.translateAndRotate(stack);muzzle.translateAndRotate(stack);
        var lip=stack.last().pose().transformPosition(new Vector3f(0,0,(s.isBaby?-7F:-10F)/16));
        return new Shape(1.5F-lip.y,head.getChild("ear_l").zRot,rig.getChild(s.isBaby?"leg_fl":"foreleg_l").xRot);
    }

    @Test void shortLiftSpansTheGruntAndLeavesTheForehoofStampAlone() {
        var model=new WildebeestModel(WildebeestModel.createBodyLayer().bakeRoot());
        var s=new WildebeestRenderState();
        s.pose=Pose.MILL;
        for(int phase=0;phase<16;phase++) {
            s.individual=phase/16F;
            float previous=0;
            for(int i=0;i<=40;i++) {
                s.ageInTicks=70+i*.25F;
                var normal=pose(model,s,0);
                var call=pose(model,s,Wildebeest.gruntLift(i*.25F));
                float rise=call.lip-normal.lip;
                assertEquals(normal.stamp,call.stamp);
                assertTrue(Math.abs(rise-previous)<.025F);
                previous=rise;
                if(i==16) {
                    assertTrue(rise>.07F&&rise<.2F,"rise "+rise);
                    assertEquals(.18F,call.ear-normal.ear,.0001);
                }
                if(i==0||i==40)assertEquals(normal,call);
            }
        }
    }

    @Test void calvesSwimmingAndEscapeIgnoreStaleEvents() {
        var s=new WildebeestRenderState();
        for(boolean calf:new boolean[]{true,false}) {
            s.isBaby=calf;
            var model=new WildebeestModel((calf?WildebeestModel.createCalfLayer():WildebeestModel.createBodyLayer()).bakeRoot());
            for(var pose:Pose.values()) {
                if(pose==Pose.MILL&&!calf)continue;
                s.pose=pose;
                assertEquals(pose(model,s,0),pose(model,s,1));
            }
        }
        assertEquals(0,Wildebeest.gruntLift(-1));
        assertEquals(0,Wildebeest.gruntLift(11));
    }
}
