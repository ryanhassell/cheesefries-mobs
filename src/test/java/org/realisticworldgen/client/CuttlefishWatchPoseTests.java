package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.CuttlefishRules;
import org.realisticworldgen.fabric.fauna.CuttlefishRules.Mode;
import org.realisticworldgen.fabric.fauna.CuttlefishRules.Skin;
import static org.junit.jupiter.api.Assertions.*;

class CuttlefishWatchPoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void theIndicationUsesAllThreeBandsAndOnlyLiftsTheShortArms() {
        var root=CuttlefishModel.createBodyLayer().bakeRoot();
        var model=new CuttlefishModel(root);
        var state=new CuttlefishRenderState();
        var arms=root.getChild("arms");
        var raised=arms.getChild("arms_raised");
        var cast=arms.getChild("tentacles");
        int seen=0;
        var point=new Vector3f();
        for(int tick=0;tick<27;tick++) {
            float lift=Math.min(.6F,(tick+1)*.09F);
            CuttlefishRenderer.fill(state,Mode.HOVER,true,Skin.CLOUDS,.42F,tick*.2F,lift,0,0,0,-1);
            state.ageInTicks=tick;
            model.setupAnim(state);
            int frame=CuttlefishRules.cloudsFrame(tick,state.individual);
            seen|=1<<frame;
            assertEquals("clouds_"+frame,CuttlefishRenderer.skinName(state.skin,frame));
            assertEquals(-1.05F*lift,raised.xRot,.0001);
            assertEquals(1F,cast.zScale);
            assertEquals(0F,cast.z);
            root.visit(new PoseStack(),(pose,path,index,cube)->{
                for(var face:cube.polygons) for(var v:face.vertices()) {
                    pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                    assertTrue(Math.abs(1.501-point.y-.10)<.18,path);
                    assertTrue(Math.hypot(point.x,point.z)<.38,path);
                }
            });
        }
        assertEquals(7,seen);
        CuttlefishRenderer.fill(state,Mode.HOVER,true,Skin.SAND,.42F,0,0,0,0,0,-1);
        model.setupAnim(state);
        assertEquals(0,raised.xRot,.0001);
    }
}
