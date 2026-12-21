package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BrineShrimpFilterPoseTests {
    @Test void surfaceLayerKeepsHeadingsAndGivesWayToScatterAndCull() {
        var root=BrineShrimpSwarmModel.createBodyLayer().bakeRoot();
        var model=new BrineShrimpSwarmModel(root);
        var s=new BrineShrimpSwarmRenderState();
        float centre=24F-BrineShrimpSwarmModel.PIVOT_Y-BrineShrimpSwarmModel.CENTRE_UP;
        for(int t=0;t<64;t++) {
            s.ageInTicks=t+.5F;
            BrineShrimpSwarmRenderer.fill(s,16,847,0);
            model.setupAnim(s);
            float[] y=new float[16];
            for(int i=0;i<16;i++) y[i]=root.getChild("m"+i).y;
            s.filtering=1;
            model.setupAnim(s);
            for(int i=0;i<16;i++) {
                var group=root.getChild("m"+i);
                assertTrue(group.visible);
                assertEquals(centre+(y[i]-centre)*.28F,group.y,1e-5);
                assertEquals(SwarmDraw.heading(847,i,s.ageInTicks),group.yRot);
                assertEquals(Math.PI,group.getChild("body").zRot,.2);
            }
            assertEquals(t%4>=2,BrineShrimpSwarmRenderer.beatFrame(s));
            s.flee=.91F;
            model.setupAnim(s);
            var m=root.getChild("m0");
            float height=m.y,pitch=m.getChild("body").xRot;
            assertEquals(t%6>=3,BrineShrimpSwarmRenderer.beatFrame(s));
            BrineShrimpSwarmRenderer.fill(s,16,847,s.flee);
            assertEquals(0,s.filtering);
            model.setupAnim(s);
            assertEquals(height,m.y);
            assertEquals(pitch,m.getChild("body").xRot);
        }
        s.distanceToCameraSq=577;
        s.filtering=1;
        model.setupAnim(s);
        assertFalse(root.getChild("m0").visible);
    }
}
