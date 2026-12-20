package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.client.RaccoonRenderState.State.*;

class RaccoonRestTests {
    @Test void foldingPawsToSleepStaysAboveGround() {check(SLEEP);}
    @Test void sittingUpToEatStaysAboveGround() {check(EAT);}
    @Test void risingToLookStaysAboveGround() {check(ALERT);}

    private static void check(RaccoonRenderState.State pose) {
        for(boolean kit:new boolean[]{false,true}) {
            var root=(kit?RaccoonModel.createKitLayer():RaccoonModel.createBodyLayer()).bakeRoot();
            var model=new RaccoonModel(root);
            var state=new RaccoonRenderState();
            state.isBaby=state.kit=kit;
            state.state=pose;
            state.weight=new float[RaccoonRenderState.State.values().length];
            for(int frame=0;frame<=40;frame++) {
                float blend=Math.min(1,frame/20F);
                state.ageInTicks=frame*3;
                state.weight[IDLE.ordinal()]=1-blend;
                state.weight[pose.ordinal()]=blend;
                model.setupAnim(state);
                float[] low={0};
                root.getExtentsForGui(new PoseStack(),v->low[0]=Math.max(low[0],v.y()*16));
                // Tiny breath and foot fidgets can move a corner by a tenth of a texel.
                assertEquals(24F,low[0],.11F,pose+" kit="+kit+" blend="+blend);
            }
        }
    }
}
