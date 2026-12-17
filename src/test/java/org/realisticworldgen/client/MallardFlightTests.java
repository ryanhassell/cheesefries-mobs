package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MallardFlightTests {
    @Test void billPointsAheadAsNeckExtendsForFlight() {
        var root=DuckModel.createBodyLayer().bakeRoot();
        var model=new DuckModel(root);
        var body=root.getChild("body");
        var base=body.getChild("neck0");
        var neck=base.getChild("neck1");
        var head=neck.getChild("head");
        var state=new DuckRenderState();
        state.fly=1;
        for(int i=0;i<=60;i++) {
            state.ageInTicks=i;
            state.beat=i/20F;
            model.setupAnim(state);
            float reach=body.xRot+base.xRot+neck.xRot;
            assertTrue(reach>1.4F);
            assertEquals(.02F,reach+head.xRot+head.getChild("bill_upper").xRot,1e-5F);
        }
    }
}
