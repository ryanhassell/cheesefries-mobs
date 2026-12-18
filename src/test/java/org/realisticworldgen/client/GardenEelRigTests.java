package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GardenEelRigTests {
    @Test void straightenBelowSandAndResetOnTheNextAnimal() {
        var model=new GardenEelRenderer.Model(GardenEelRenderer.Model.layer().bakeRoot());
        var state=new GardenEelRenderer.State();
        state.extension=1;
        model.setupAnim(state);
        assertEquals(.5F,model.base.xScale,.001);
        assertEquals(24,model.base.y,.001);
        float bend=model.neck.xRot;
        assertTrue(bend>.35F);
        state.ageInTicks=29;
        model.setupAnim(state);
        assertNotEquals(bend,model.neck.xRot);
        state.extension=.5F;
        model.setupAnim(state);
        assertTrue(model.base.y>31&&model.base.y<32);
        assertTrue(model.neck.xRot<bend*.5F);
        state.extension=0;
        model.setupAnim(state);
        assertFalse(model.base.visible);
        state.extension=1;
        model.setupAnim(state);
        assertTrue(model.base.visible);
        assertEquals(24,model.base.y,.001);
    }
}
