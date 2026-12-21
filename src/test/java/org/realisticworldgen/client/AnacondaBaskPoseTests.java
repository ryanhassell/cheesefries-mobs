package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AnacondaBaskPoseTests {
    private final AnacondaRenderer.Model model=new AnacondaRenderer.Model(AnacondaRenderer.Model.layer().bakeRoot());
    private final AnacondaRenderer.State state=new AnacondaRenderer.State();

    @Test void restsInALooseCurveWithTheMealVisible() {
        state.grounded=true;
        state.bask=state.meal=1;
        model.setupAnim(state);
        float chest=model.breast.yRot,head=model.head.xRot;
        assertTrue(chest>.35&&model.neck.yRot<-.35&&model.waist.yRot<-.35&&model.tail.yRot>.35);
        for(int t=1;t<=80;t++) {
            state.ageInTicks=t;
            model.setupAnim(state);
            assertEquals(chest,model.breast.yRot,.001F);
            assertTrue(model.waist.xScale>1.3);
            assertEquals(1,model.waist.xScale*model.flank.xScale,.001F);
        }
        assertNotEquals(head,model.head.xRot,.001F);
    }

    private void noBask() {
        state.bask=1;
        model.setupAnim(state);
        float chest=model.breast.yRot,tail=model.tail.yRot;
        state.bask=0;
        model.setupAnim(state);
        assertEquals(chest,model.breast.yRot,.001F);
        assertEquals(tail,model.tail.yRot,.001F);
    }

    @Test void noStaleBendWhenUnfedSwimmingSlidingWarningOrWrapping() {
        state.grounded=true;
        noBask();
        state.meal=1;
        state.grounded=false;
        noBask();
        state.grounded=true;
        state.walkAnimationSpeed=1;
        noBask();
        state.walkAnimationSpeed=0;
        state.lift=1;
        noBask();
        state.lift=0;
        state.ring=1;
        noBask();
    }
}
