package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RedPandaRigTests {
    @Test void headFirstDescentKeepsFeetTowardBark() {
        var model=new RedPandaRenderer.Model(RedPandaRenderer.Model.layer().bakeRoot());
        var s=new RedPandaRenderer.State();
        s.climb=1;
        s.ageInTicks=2;
        model.setupAnim(s);
        assertEquals(-Math.PI/2,model.body.xRot,.001);
        assertTrue(model.frontR.xRot>.3F);
        assertEquals(model.frontR.xRot,model.rearL.xRot);
        assertEquals(-model.frontR.xRot,model.frontL.xRot);
        s.down=1;
        model.setupAnim(s);
        assertEquals(Math.PI,model.body.zRot,.001);
        assertEquals(-Math.PI/2,model.body.xRot,.001);
        s.climb=s.down=0;
        model.setupAnim(s);
        assertEquals(0,model.body.zRot);
        assertEquals(0,model.frontR.xRot);
    }

    @Test void pawsTuckOnBranchAndMeetForBamboo() {
        var model=new RedPandaRenderer.Model(RedPandaRenderer.Model.layer().bakeRoot());
        var s=new RedPandaRenderer.State();
        s.rest=1;
        model.setupAnim(s);
        assertTrue(model.body.y>19&&model.frontR.xRot<-.9&&model.rearR.xRot>.9);
        float tail=model.tail.yRot;
        s.rest=0;
        s.meal=1;
        model.setupAnim(s);
        assertTrue(model.tail.yRot<tail&&model.body.xRot<-.5);
        assertEquals(model.frontR.xRot,model.frontL.xRot);
        float jaw=model.muzzle.y;
        s.ageInTicks=4;
        model.setupAnim(s);
        assertTrue(model.muzzle.y<jaw);
        s.meal=0;
        model.setupAnim(s);
        assertEquals(1.3F,model.muzzle.y);
        assertEquals(2.1F,model.rearR.y);
    }
}
