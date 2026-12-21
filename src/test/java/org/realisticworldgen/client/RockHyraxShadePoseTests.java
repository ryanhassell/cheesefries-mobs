package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.RockHyrax;
import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.client.RockHyraxRenderState.Pose.*;

class RockHyraxShadePoseTests {
    @Test void movementStillWinsAndAlarmBlendsOutOfShade() {
        var shade=RockHyrax.Work.SHADE;
        assertEquals(SHADE,RockHyraxRenderer.pose(shade,false,0));
        assertEquals(WALK,RockHyraxRenderer.pose(shade,false,.2F));
        assertEquals(SCURRY,RockHyraxRenderer.pose(shade,false,.8F));
        assertEquals(HOP,RockHyraxRenderer.pose(shade,true,.8F));
        var blend=new RockHyraxRenderer.Blend();
        blend.ease(SHADE,0);
        blend.ease(ALARM,3);
        assertEquals(.5F,blend.weight[SHADE.ordinal()]);
        blend.ease(ALARM,6);
        assertEquals(1F,blend.weight[ALARM.ordinal()]);
        assertEquals(0F,blend.weight[SHADE.ordinal()]);
    }

    @Test void alertCrouchKeepsFourFeetOnStoneAndScansTheOpening() {
        for(boolean young:new boolean[]{false,true}) {
            var root=(young?RockHyraxModel.createYoungLayer():RockHyraxModel.createBodyLayer()).bakeRoot();
            var model=new RockHyraxModel(root,young);
            var state=new RockHyraxRenderState();
            var head=root.getChild("head");
            var ear=head.getChild("ear_left");
            float low=10,high=-10,fold=10,flick=-10;
            for(int i=0;i<120;i++) {
                float weight=Math.min(1,i/6F);
                state.set(SHADE);
                state.ageInTicks=i;
                state.weight[IDLE.ordinal()]=1-weight;
                state.weight[SHADE.ordinal()]=weight;
                model.setupAnim(state);
                int[] feet={0};
                root.visit(new PoseStack(),(pose,path,n,cube)->{
                    var v=new Vector3f();
                    float bottom=-100;
                    for(var side:cube.polygons)for(var vertex:side.vertices()) {
                        pose.pose().transformPosition(vertex.worldX(),vertex.worldY(),vertex.worldZ(),v);
                        bottom=Math.max(bottom,16*v.y);
                    }
                    assertTrue(bottom<=24.025F,path+" below ground");
                    if(path.contains("leg_")) {
                        assertEquals(24,bottom,.025,path);
                        feet[0]++;
                    }
                });
                assertEquals(4,feet[0]);
                low=Math.min(low,head.yRot);high=Math.max(high,head.yRot);
                fold=Math.min(fold,ear.zRot);flick=Math.max(flick,ear.zRot);
            }
            assertTrue(high-low>.9F&&flick-fold>.28F);
            float awake=head.y;
            state.set(SLEEP);
            model.setupAnim(state);
            assertTrue(head.y>awake+.8F);
        }
    }
}
