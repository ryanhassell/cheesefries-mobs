package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AnteaterReachTests {
    @Test void aLiveCatchLiftsAndSweepsTheSnoutThenSettles() {
        var root=GiantAnteaterModel.createBodyLayer().bakeRoot();
        var model=new GiantAnteaterModel(root);
        var state=new GiantAnteaterRenderState();
        var tip=new Vector3f();
        float low=0,high=0,initial=0;
        for(int i=0;i<=56;i++) {
            state.shakePhase=i/56F;
            state.sip=Math.max(0,1-i*.03F);
            model.setupAnim(state);
            root.visit(new PoseStack(),(part,path,index,cube)->{
                if(path.endsWith("/snout")&&index==1)
                    part.pose().transformPosition(0,cube.maxY/16,cube.minZ/16,tip);
            });
            float above=24-16*tip.y;
            assertTrue(above>0,"lower jaw meets floor at "+i);
            if(i==0) initial=above;
            if(i==28) assertTrue(above>initial+4,"muzzle rises clear of the work");
            if(i==0||i==56) assertEquals(0,tip.x,.0001F);
            low=Math.min(low,16*tip.x);
            high=Math.max(high,16*tip.x);
        }
        assertTrue(low<-2&&high>2,"the tip should sweep both ways");
    }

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
