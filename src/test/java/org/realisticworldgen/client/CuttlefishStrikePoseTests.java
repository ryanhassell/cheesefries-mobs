package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.CuttlefishRules;

import static org.junit.jupiter.api.Assertions.*;

class CuttlefishStrikePoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void tipTracksTheSixTickCastAndTheBaseStaysInsideTheArms() {
        var root=CuttlefishModel.createBodyLayer().bakeRoot();
        var model=new CuttlefishModel(root);
        var state=new CuttlefishRenderState();
        var arms=root.getChild("arms");
        var tentacles=arms.getChild("tentacles");
        float previous=0;
        for(int i=0;i<=48;i++) {
            float age=i/8F;
            float extension=CuttlefishRules.tentacleAt(age);
            CuttlefishRenderer.fill(state,CuttlefishRules.Mode.STRIKE,true,CuttlefishRules.Skin.CLOUDS,
                    .4F,age*.2F,1,0,extension,0,-1);
            state.ageInTicks=age;
            model.setupAnim(state);
            if(i>0)assertTrue(i<=24?extension>previous:extension<previous);
            previous=extension;
            assertTrue(tentacles.z+.9F*tentacles.zScale> -2,"detached base");
            assertEquals(-1.9F-3.5F*extension,tentacles.z-1.9F*tentacles.zScale,.001);
            if(i==24) {
                var pose=new PoseStack();
                arms.translateAndRotate(pose);
                tentacles.translateAndRotate(pose);
                var tip=pose.last().pose().transformPosition(0,0,-1.9F/16,new Vector3f());
                assertEquals(.52,-tip.z,.01);
                assertEquals(.10,1.5-tip.y,.003);
            }
        }
        assertEquals(0,tentacles.z);
        assertEquals(1,tentacles.zScale);
    }

    @Test void aPartlyEasedStalkAlsoTouchesAtTheRealTip() {
        var root=CuttlefishModel.createBodyLayer().bakeRoot();
        var model=new CuttlefishModel(root);
        var state=new CuttlefishRenderState();
        var arms=root.getChild("arms");
        var tentacles=arms.getChild("tentacles");
        state.pose=CuttlefishRenderState.Pose.STRIKE;
        state.tentacle=1;
        for(int i=0;i<=8;i++) {
            state.weight=new float[CuttlefishRenderState.Pose.values().length];
            state.weight[CuttlefishRenderState.Pose.STALK.ordinal()]=i/8F;
            state.weight[CuttlefishRenderState.Pose.HOVER.ordinal()]=1-i/8F;
            CuttlefishRenderer.easeTo(state.weight,state.pose,3);
            model.setupAnim(state);
            var pose=new PoseStack();
            arms.translateAndRotate(pose);
            tentacles.translateAndRotate(pose);
            var tip=pose.last().pose().transformPosition(0,0,-1.9F/16,new Vector3f());
            assertEquals(.52,-tip.z,.01);
            assertEquals(.10,1.5-tip.y,.003);
        }
    }
}
