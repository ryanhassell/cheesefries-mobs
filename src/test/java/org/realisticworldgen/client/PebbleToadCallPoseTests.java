package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.PebbleToad;

import static org.junit.jupiter.api.Assertions.*;

class PebbleToadCallPoseTests {
    @Test void aPeepMakesThreeDistinctThroatPulsesThenReturnsToRest() {
        var model=new PebbleToadModel(PebbleToadModel.createBodyLayer().bakeRoot());
        var state=new PebbleToadRenderState();
        var spin=model.root().getChild("spin");
        var head=spin.getChild("head");
        var body=spin.getChild("body");
        model.setupAnim(state);
        var rest=head.storePose();
        int peaks=0;
        boolean raised=false;
        for(int tick=1;tick<=PebbleToad.PEEP_TICKS;tick++) {
            state.peep=tick==PebbleToad.PEEP_TICKS?0:Math.round(100F*tick/PebbleToad.PEEP_TICKS)/100F;
            model.setupAnim(state);
            boolean lifting=body.yScale>1.1F;
            if(lifting)assertTrue(head.xRot<rest.xRot()-.20F);
            if(lifting&&!raised)peaks++;
            raised=lifting;
        }
        assertEquals(3,peaks);
        assertEquals(rest,head.storePose());
        assertEquals(1F,body.yScale);
    }
}
