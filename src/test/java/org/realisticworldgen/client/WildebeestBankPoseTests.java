package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Wildebeest;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.client.WildebeestRenderState.Pose;

class WildebeestBankPoseTests {
    private final PoseStack stack=new PoseStack();
    private final Vector3f point=new Vector3f();

    private float checkPose(WildebeestModel model,WildebeestRenderState state) {
        model.setupAnim(state);
        float[] low={2,2,2,2,2,2};
        model.root().visit(stack,(matrix,path,index,cube)->{
            int part=switch(path.substring(path.lastIndexOf('/')+1)) {
                case "foreleg_l","leg_fl" -> 0;
                case "foreleg_r","leg_fr" -> 1;
                case "hindleg_l","leg_hl" -> 2;
                case "hindleg_r","leg_hr" -> 3;
                case "muzzle" -> 4;
                default -> 5;
            };
            for(var face:cube.polygons)for(var v:face.vertices()) {
                matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                low[part]=Math.min(low[part],1.5F-point.y);
            }
        });
        for(int i=0;i<4;i++)assertEquals(0,low[i],.001);
        assertTrue(low[4]>.01F&&low[5]>.01F,"face, beard and tail clear of ground");
        return low[4];
    }

    @Test void bothAgesPlantAllFourFeetAndSwallowMoreDeeplyThanTheyChew() {
        for(boolean calf:new boolean[]{false,true}) {
            var model=new WildebeestModel((calf?WildebeestModel.createCalfLayer():WildebeestModel.createBodyLayer()).bakeRoot());
            var state=new WildebeestRenderState();
            state.isBaby=calf;
            float idle=checkPose(model,state);
            for(var pose:new Pose[]{Pose.DRINK,Pose.GRAZE}) {
                state.pose=pose;
                state.ageInTicks=state.dip=0;
                assertEquals(idle,checkPose(model,state),.0001);
                for(int step=1;step<=20;step++) {
                    state.dip=step*.05F;
                    checkPose(model,state);
                }
                float low=2,high=0;
                for(int t=0;t<60;t++) {
                    state.ageInTicks=t;
                    float muzzle=checkPose(model,state);
                    low=Math.min(low,muzzle);high=Math.max(high,muzzle);
                }
                assertTrue(low<.08F&&high<idle);
                if(pose==Pose.DRINK)assertTrue(high-low>(calf?.045F:.15F));
                else assertTrue(high-low<.04F);
            }
        }
    }

    @Test void oldPoseOrdinalsRemainPairedWithTheServer() {
        assertEquals(9,Wildebeest.Work.SLEEP.ordinal());
        assertEquals(10,Wildebeest.Work.DRINK.ordinal());
        for(var action:Wildebeest.Work.values())assertEquals(action.name(),Pose.values()[action.ordinal()].name());
    }
}
