package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.MarineIguana;
import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.client.MarineIguanaRenderState.Pose;

class IguanaForagePoseTests {
    @Test void adultClingsAndLetsGo() {check(false);}
    @Test void hatchlingClingsAndLetsGo() {check(true);}

    private void check(boolean young) {
        var root=(young?MarineIguanaModel.hatchling():MarineIguanaModel.adult()).bakeRoot();
        var model=new MarineIguanaModel(root);
        var jaw=(young?root:root.getChild("neck")).getChild("head").getChild("jaw");
        var state=new MarineIguanaRenderState();
        state.hatchling=young;
        float opened=0;
        for(int tick=0;tick<60;tick++) {
            state.ageInTicks=tick;
            state.pose=MarineIguanaRenderState.poseOf(MarineIguana.Work.CLING_GRAZE,.9F);
            assertEquals(Pose.CLING_GRAZE,state.pose);
            model.setupAnim(state);
            opened=Math.max(opened,jaw.xRot);
            for(var name:new String[]{"leg_fr","leg_fl","leg_hr","leg_hl"}) {
                var foot=root.getChild(name);
                float reach=MarineIguanaModel.footReach(foot.xRot,foot.yRot,foot.zRot,young?1:2,young?.5F:1);
                assertEquals(24F,foot.y+reach,.0001F);
            }
            state.pose=MarineIguanaRenderState.poseOf(MarineIguana.Work.SWIM,0);
            model.setupAnim(state);
            assertEquals(0F,jaw.xRot,.0001F);
            assertTrue(root.getChild("leg_fr").xRot>1);
        }
        assertTrue(opened>.09F);
    }
}
