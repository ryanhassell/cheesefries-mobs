package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Pike;
import static org.junit.jupiter.api.Assertions.*;

class PikeShelterPoseTests {
    @Test void leavingCoverBlendsFromStraightSpineToTailTrim() {
        var state=new PikeRenderState();
        state.individual=.25F;
        float peak=0;
        for(int tick=0;tick<83;tick++) {
            state.ageInTicks=tick;
            state.weight=null;
            state.mode=Pike.Mode.LURK;
            var hidden=PikeModel.blended(state);
            assertEquals(0,hidden[PikeModel.TAIL_YAW]);
            state.mode=Pike.Mode.HOVER;
            var exposed=PikeModel.blended(state);
            peak=Math.max(peak,Math.abs(exposed[PikeModel.TAIL_YAW]));
            state.weight=new float[Pike.Mode.values().length];
            state.weight[Pike.Mode.LURK.ordinal()]=.5F;
            state.weight[Pike.Mode.HOVER.ordinal()]=.5F;
            var halfway=PikeModel.blended(state);
            for(int i=0;i<halfway.length;i++)assertEquals((hidden[i]+exposed[i])*.5F,halfway[i],.00001F);
        }
        assertTrue(peak>.08F);
    }
}
