package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.SculpinRules;
import static org.junit.jupiter.api.Assertions.*;

class SculpinLedgePoseTests {
    @Test void fansFoldForTheHopAndUnfoldUnderTheShelf() {
        var root=SculpinModel.createBodyLayer().bakeRoot();
        var model=new SculpinModel(root);
        var body=root.getChild("body");
        var fan=body.getChild("pec_pos");
        var state=new SculpinRenderState();
        float fins=1;
        for(int t=1;t<=24;t++) {
            boolean rest=t>SculpinRules.HOP_TICKS;
            fins=SculpinRules.fins(fins,rest);
            state.ageInTicks=t;
            SculpinRenderer.fill(state,rest?0F:t/(float)SculpinRules.HOP_TICKS,rest?0:t,fins,0,0,.5F);
            model.setupAnim(state);
            if(t==4) {
                assertTrue(fan.xScale<.94F);
                assertTrue(body.y<SculpinModel.BODY_Y);
            }
            if(t==9) assertTrue(state.settle>0F);
        }
        // Resting fins still flutter. Compare to a fresh model at the same age and phase.
        var idleRoot=SculpinModel.createBodyLayer().bakeRoot();
        var idle=new SculpinRenderState();
        idle.ageInTicks=state.ageInTicks;
        idle.individual=state.individual;
        new SculpinModel(idleRoot).setupAnim(idle);
        for(var side:new String[]{"pec_pos","pec_neg"}) {
            var rest=idleRoot.getChild("body").getChild(side);
            var settled=body.getChild(side);
            assertEquals(rest.xScale,settled.xScale,.00001F);
            assertEquals(rest.yRot,settled.yRot,.00001F);
            assertEquals(rest.zRot,settled.zRot,.00001F);
        }
        assertEquals(1F,state.fins);
        assertEquals(SculpinModel.BODY_Y,body.y,.01F);
        assertEquals(0F,state.settle);
    }

    @Test void anEscapeSuppressesTheSettle() {
        assertEquals(0F,SculpinRenderer.settleOf(0F,.5F,true));
        assertTrue(SculpinRenderer.settleOf(0F,.5F,false)>0);
    }
}
