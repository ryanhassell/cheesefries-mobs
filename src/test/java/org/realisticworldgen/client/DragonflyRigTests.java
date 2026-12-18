package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Dragonfly;
import static org.junit.jupiter.api.Assertions.*;

class DragonflyRigTests {
    @Test void foreAndHindWingsBeatIndependentlyAndFoldTheLegs() {
        var model=new DragonflyRenderer.Model(DragonflyRenderer.Model.layer().bakeRoot());
        var s=new DragonflyRenderer.State();
        s.flight=Dragonfly.Flight.PERCH;
        model.setupAnim(s);
        float front=model.foreR.zRot,back=model.hindR.zRot;
        assertTrue(front<0&&back>0);
        float foot=model.legsR.y;
        s.air=1;
        s.flight=Dragonfly.Flight.DART;
        float low=10,high=-10;
        boolean split=false;
        for(int i=0;i<40;i++) {
            s.ageInTicks=i/4F;
            model.setupAnim(s);
            assertEquals(-model.foreR.zRot,model.foreL.zRot,.0001);
            assertEquals(-model.hindR.zRot,model.hindL.zRot,.0001);
            assertTrue(model.legsR.y<foot&&model.legsL.y<foot);
            low=Math.min(low,model.foreR.zRot);
            high=Math.max(high,model.foreR.zRot);
            if(model.foreR.zRot*model.hindR.zRot<-.02)split=true;
        }
        assertTrue(low<-.55F&&high>.45F&&split);
        s.air=0;
        s.flight=Dragonfly.Flight.PERCH;
        model.setupAnim(s);
        assertEquals(foot,model.legsR.y);
        assertEquals(front,model.foreR.zRot);
        assertEquals(back,model.hindR.zRot);
    }
}
