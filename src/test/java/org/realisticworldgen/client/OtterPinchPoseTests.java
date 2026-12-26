package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.RiverOtter;
import org.realisticworldgen.fabric.mob.MobBehaviour.Doing;

import static org.junit.jupiter.api.Assertions.*;

class OtterPinchPoseTests {
    @BeforeAll static void setup() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final RiverOtterModel model=new RiverOtterModel(RiverOtterModel.createBodyLayer().bakeRoot());

    private Vector3f nose(RiverOtterRenderState state,float phase) {
        state.recoil=phase;
        model.setupAnim(state);
        var pose=new PoseStack();
        for(var joint:model.toMouth()) joint.translateAndRotate(pose);
        return pose.last().pose().transformPosition(0,0,-2F/16,new Vector3f()).mul(16);
    }

    @Test void emptyMuzzleSnapsUpAndFlicksBackWithoutSteeringTheSwimmer() {
        var state=new RiverOtterRenderState();
        for(int pitch:new int[]{-60,0,60}) {
            state.xRot=pitch;
            state.swim=1;
            float up=0,right=0,left=0;
            for(int frame=0;frame<=RiverOtter.RECOIL_TICKS*4;frame++) {
                float tick=frame*.25F;
                state.doing=tick<2?Doing.CHASE:Doing.IDLE;
                state.chase=(float)Math.pow(.78,Math.max(0,tick-2));
                state.ageInTicks=42+tick;
                var rest=nose(state,0);
                float body=model.body.xRot,leg=model.body.getChild("limb0").xRot;
                var delta=nose(state,tick/RiverOtter.RECOIL_TICKS).sub(rest);
                assertEquals(body,model.body.xRot);
                assertEquals(leg,model.body.getChild("limb0").xRot);
                if(tick==0||tick==RiverOtter.RECOIL_TICKS) assertEquals(0F,delta.length());
                up=Math.max(up,-delta.y);
                left=Math.min(left,delta.x);
                right=Math.max(right,delta.x);
            }
            assertTrue(up>.9F&&left<-.3F&&right>.3F,"lift "+up+" turn "+left+" to "+right);
        }
    }

    @Test void noRecoilOnPupsAndNoCarryOverToMealsPlayOrTheNextSwimmer() {
        var state=new RiverOtterRenderState();
        state.swim=1;
        state.doing=Doing.IDLE;
        var idle=nose(state,0);
        assertTrue(nose(state,.3F).distance(idle)>1);
        assertEquals(idle,nose(state,0));
        state.isBaby=true;
        assertEquals(idle,nose(state,.3F));
        state.isBaby=false;
        for(var doing:new Doing[]{Doing.BROWSE,Doing.HAUL,Doing.GROOM,Doing.SLIDE,Doing.PLAY}) {
            state.doing=doing;
            assertEquals(nose(state,0),nose(state,.3F));
        }
    }
}
