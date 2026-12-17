package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PenguinAttachmentTests {
    @Test void callingAndCarryingUseSeparateBillAndAccessoryPivots() {
        for(var design:PenguinModel.Design.values()) {
            var root=PenguinModel.createBodyLayer(design).bakeRoot();
            var model=new PenguinModel(root,design);
            var head=root.getChild("body").getChild("head");
            var upper=head.getChild("bill_upper");
            var lower=head.getChild("bill_lower");
            var stone=upper.getChild("pebble");
            var state=new PenguinRenderState();
            state.upright=1;
            model.setupAnim(state);
            assertEquals(0F,stone.xScale);
            assertEquals(design==PenguinModel.Design.EMPEROR,root.hasChild("egg"));
            if(design==PenguinModel.Design.EMPEROR) {
                assertFalse(root.getChild("egg").visible);
                state.egg=state.pouch=1;
                model.setupAnim(state);
                assertTrue(root.getChild("egg").visible);
            } else if(design==PenguinModel.Design.ADELIE) {
                state.pebble=1;
                model.setupAnim(state);
                assertEquals(1F,stone.xScale);
                assertTrue(lower.xRot>upper.xRot+.2F);
            }
            if(!design.chick) {
                state.egg=state.pouch=state.pebble=0;
                state.call=1;
                float wide=0;
                for(int i=0;i<56;i++) {
                    state.callPhase=i/56F;
                    state.ageInTicks=i;
                    model.setupAnim(state);
                    assertEquals(0F,stone.xScale);
                    if(root.hasChild("egg"))assertFalse(root.getChild("egg").visible);
                    wide=Math.max(wide,lower.xRot-upper.xRot);
                }
                assertTrue(wide>.3F);
            }
        }
    }
}
