package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AnteaterReachTests {
    @Test void tongueReachesTheGroundThreeTimesWithoutPassingThroughIt() {
        var root=GiantAnteaterModel.createBodyLayer().bakeRoot();
        var model=new GiantAnteaterModel(root);
        var state=new GiantAnteaterRenderState();
        state.sip=1;
        boolean touching=false;
        int contacts=0;
        var tip=new Vector3f();
        for(int i=0;i<=240;i++) {
            state.phase=i/240F;
            state.ageInTicks=state.phase*90;
            model.setupAnim(state);
            root.visit(new PoseStack(),(part,path,index,cube)->{
                if(path.endsWith("/tongue"))part.pose().transformPosition(0,cube.maxY/16,cube.minZ/16,tip);
            });
            float clearance=24F-16F*tip.y;
            assertTrue(clearance>=0,"Tongue below ground at "+state.phase+" by "+(-clearance));
            if(clearance<.55F && !touching) contacts++;
            touching=clearance<.55F;
        }
        assertEquals(3,contacts);
    }
}
