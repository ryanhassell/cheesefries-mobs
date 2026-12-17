package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StreambedTests {
    private static void aboveBed(String species, net.minecraft.client.model.geom.ModelPart root) {
        root.visit(new PoseStack(), (pose,path,index,cube)->{
            for (var face : cube.polygons) for (var v : face.vertices()) {
                var p = pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                assertTrue(p.isFinite());
                if (p.y * 16 > 24.001F) fail(species + path + " reaches " + p.y * 16);
            }
        });
    }

    @Test void channelCatfishProbesAndTurnsClearTheBed() {
        var root=CatfishModel.createBodyLayer().bakeRoot();
        var model=new CatfishModel(root);
        for (float individual : new float[]{.1F,.82F}) {
            for (int mode=0;mode<4;mode++) {
                var s=new CatfishRenderState();
                s.individual=individual;
                s.settled=mode==0?1:mode==3?.55F:0;
                s.sweep=mode==0?.2F:1;
                s.walkAnimationSpeed=mode==0?0:mode==2?1:.37F;
                s.flee=mode==2?1:0;
                for (int i=0;i<180;i++) {
                    s.ageInTicks=i;
                    s.walkAnimationPos=i*.173F;
                    s.barbels=i*.029F;
                    model.setupAnim(s);
                    aboveBed("catfish",root);
                }
            }
        }
    }

    @Test void aStartledCatfishFoldsItsFinsAndDrivesTheTailHarder() {
        var root=CatfishModel.createBodyLayer().bakeRoot();
        var model=new CatfishModel(root);
        var front=root.getChild("body_front");
        var tail=front.getChild("body_back").getChild("tail");
        var fin=front.getChild("pectoral_left");
        var head=front.getChild("head");
        var s=new CatfishRenderState();
        s.walkAnimationSpeed=.6F;
        s.sweep=1;
        model.setupAnim(s);
        assertTrue(Math.abs(head.getChild("barbel_left").yRot+head.getChild("barbel_right").yRot)>.05F);
        float stroke=Math.abs(tail.yRot), reach=Math.abs(fin.yRot);
        s.flee=1;
        model.setupAnim(s);
        assertTrue(Math.abs(tail.yRot)>stroke+.1F);
        assertTrue(Math.abs(fin.yRot)<reach-.1F);
        s.settled=1;
        s.flee=0;
        model.setupAnim(s);
        assertTrue(Math.abs(fin.yRot)>reach+.1F);
    }

    @Test void olmLiftsItsFeetAndKeepsTheTailOutOfTheBed() {
        var root=CaveOlmModel.createBodyLayer().bakeRoot();
        var model=new CaveOlmModel(root);
        for(int pass=0;pass<4;pass++) {
            var s=new CaveOlmRenderState();
            s.individual=pass*.27F;
            for(int i=0;i<360;i++) {
                s.ageInTicks=pass*22083F+i;
                s.stir=Math.clamp(Math.min(i-80,280-i)/24F,0,1);
                s.take=i>=298&&i<=320?(i-298)/22F:0;
                model.setupAnim(s);
                aboveBed("olm",root);
            }
        }
    }

    @Test void olmRisesAndReturnsToItsStartingPositionAfterAStrike() {
        var root=CaveOlmModel.createBodyLayer().bakeRoot();
        var model=new CaveOlmModel(root);
        var body=root.getChild("body");
        var s=new CaveOlmRenderState();
        model.setupAnim(s);
        float bed=body.y,start=body.z;
        s.take=.5F;
        model.setupAnim(s);
        assertTrue(body.y<bed && body.z<start-1);
        s.take=1;
        model.setupAnim(s);
        assertEquals(start,body.z,.001F);
        assertEquals(bed,body.y,.001F);
    }

}
