package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MeerkatLessonPoseTests {
    @Test void thePupScratchesWithAlternatingPawsAndResets() {
        var pup=new MeerkatModel(MeerkatModel.createPupLayer().bakeRoot());
        var state=new MeerkatRenderState();
        state.isBaby=true;
        state.state=MeerkatRenderState.State.FORAGE;
        var chest=pup.rootPart().getChild("hips").getChild("chest");
        var left=chest.getChild("leg_fl");
        var right=chest.getChild("leg_fr");
        int l=0,r=0;
        for(int t=0;t<24;t++) {
            state.ageInTicks=t;
            pup.setupAnim(state);
            if(left.xRot-right.xRot>1)l++;
            if(right.xRot-left.xRot>1)r++;
        }
        assertTrue(l>=4&&r>=4);
        state.state=MeerkatRenderState.State.IDLE;
        pup.setupAnim(state);
        assertEquals(left.xRot,right.xRot,.01F);
    }
}
