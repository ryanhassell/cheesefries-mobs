package org.realisticworldgen.fabric.fauna;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.OstrichModel;
import static org.junit.jupiter.api.Assertions.*;

class OstrichLessonTests {
    @BeforeAll static void boot() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void imitationStartsUprightAndTakesOneChickCycle() {
        assertEquals(OstrichModel.CHICK_PECK_TICKS,Ostrich.CHICK_PECK);
        for(int age=0;age<60;age++)for(float individual:new float[]{0,.05F,.25F,.5F,.8F,.999F,1F}) {
            int wait=Ostrich.peckDelay(age,individual);
            assertTrue(wait>=4&&wait<4+Ostrich.CHICK_PECK);
            for(int offset:new int[]{0,Ostrich.CHICK_PECK}) {
                float phase=OstrichModel.phaseOf(Ostrich.Work.PECK,true,0,age+wait+offset,individual);
                assertTrue(Math.min(phase,1-phase)<.017F);
            }
        }
    }
}
