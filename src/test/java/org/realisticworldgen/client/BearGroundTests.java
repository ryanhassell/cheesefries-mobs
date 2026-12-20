package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BearGroundTests {
    private static class Rig {
        final BrownBearRenderState state=new BrownBearRenderState();
        final ModelPart root;
        final BrownBearModel model;

        Rig(boolean black,boolean cub) {
            root=(cub?BrownBearModel.createCubLayer(black):BrownBearModel.createBodyLayer(black)).bakeRoot();
            model=new BrownBearModel(root,cub);
            state.isBaby=cub;
        }

        float bottom() {
            model.setupAnim(state);
            float[] floor={-100};
            var point=new Vector3f();
            root.visit(new PoseStack(),(pose,path,index,cube)->{
                if(path.endsWith("/salmon")&&!state.salmon) return;
                for(var face:cube.polygons) for(var v:face.vertices()) {
                    pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                    floor[0]=Math.max(floor[0],point.y*16);
                }
            });
            return floor[0];
        }
    }

    @Test void dayBedFoldsAndUnfoldsWithoutBuryingPaws() {settle(false);}
    @Test void bothCoatsSettleIntoSleepAndWakeWithTheirFeetOnTheGround() {settle(true);}

    @Test void lookingAtForageDoesNotBuryTheCubsMuzzle() {feed(true);}
    @Test void aLookTargetCannotPullTheHeldSalmonThroughTheGround() {feed(false);}

    private static void feed(boolean grazing) {
        for(boolean black:new boolean[]{true,false}) for(boolean cub:new boolean[]{true,false}) {
            var rig=new Rig(black,cub);
            var s=rig.state;
            s.fat=.35F;
            s.salmon=!grazing;
            for(int tick=0;tick<64;tick++) {
                s.ageInTicks=tick;
                s.yRot=50F*(float)Math.sin(.12F*tick);
                for(float amount:new float[]{.31F,.5F,.8F,1F}) {
                    s.graze=grazing?amount:0;
                    s.feed=grazing?0:amount;
                    for(float pitch:new float[]{0,20,40,60}) {
                        s.xRot=pitch;
                        float floor=rig.bottom();
                        assertTrue(floor<=24.05F,"below ground "+floor+" cub="+cub+" gaze="+pitch+" pose="+amount);
                        if(amount==1) assertTrue(floor>=23.95F,"all four feet off the ground");
                    }
                }
            }
        }
    }

    private static void settle(boolean sleep) {
        for(boolean black:new boolean[]{false,true}) for(boolean cub:new boolean[]{false,true}) {
            var rig=new Rig(black,cub);
            var s=rig.state;
            for(float fat:new float[]{0,.35F,1}) for(int i=0;i<=100;i++) {
                s.fat=fat;
                s.individual=.37F;
                s.ageInTicks=i;
                float amount=Math.min(1,Math.min(i,100-i)/30F);
                s.rest=sleep?0:amount;
                s.sleep=sleep?amount:0;
                float floor=rig.bottom();
                assertTrue(floor>=23.7F&&floor<=24.05F,
                        "ground at "+floor+" black="+black+" cub="+cub+" pose="+amount);
            }
        }
    }
}
