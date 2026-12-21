package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CapybaraGrazePoseTests {
    private final CapybaraRenderer.Model model=new CapybaraRenderer.Model(CapybaraRenderer.Model.layer().bakeRoot());
    private final CapybaraRenderer.State state=new CapybaraRenderer.State();

    private float chest(float graze) {
        state.graze=graze;
        model.setupAnim(state);
        return model.chest.xRot;
    }

    @Test void dipsOnlyWithGrassAndLiftsOnRelease() {
        state.grounded=true;
        for(int tick=0;tick<240;tick++) {
            state.ageInTicks=tick;
            float up=chest(0);
            assertTrue(Math.abs(up)<.05F);
            float down=chest(1);
            assertTrue(down>.55F);
            assertEquals((up+down)/2,chest(.5F),.001F);
            assertEquals(up,chest(0),.001F);
        }
    }

    @Test void oldLookTargetCannotLiftTheHeadMidBite() {
        state.grounded=true;
        state.xRot=-12;
        chest(1);
        float low=model.head.xRot;
        state.xRot=12;
        chest(1);
        assertEquals(low,model.head.xRot,.001F);
    }

    @Test void noResidualBiteWhileAirborneRunningOrBathing() {
        assertEquals(chest(0),chest(1),.001F);
        state.grounded=true;
        state.walkAnimationSpeed=1;
        assertEquals(chest(0),chest(1),.001F);
        state.walkAnimationSpeed=0;
        state.wet=state.soak=1;
        state.greeting=7;
        assertEquals(chest(0),chest(1),.001F);
    }
}
