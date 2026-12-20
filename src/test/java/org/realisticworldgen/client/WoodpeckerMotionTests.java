package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WoodpeckerMotionTests {
    private final ModelPart root=WoodpeckerModel.createBodyLayer().bakeRoot();
    private final WoodpeckerModel model=new WoodpeckerModel(root);
    private final WoodpeckerRenderState state=new WoodpeckerRenderState();

    @Test void grubDeliveryDoesNotOverlapPreeningOrIdleCalls() {
        var head=root.getChild("body").getChild("neck0").getChild("head");
        var upper=head.getChild("bill_upper");
        var lower=head.getChild("bill_lower");
        var grub=upper.getChild("grub");
        state.clung=1;
        boolean called=false,preened=false;
        for(int tick=0;tick<200;tick++) {
            state.ageInTicks=tick;
            state.grub=1;
            model.setupAnim(state);
            assertTrue(grub.visible);
            assertEquals(0,upper.xRot,.001F);
            assertEquals(0,lower.xRot,.001F);
            assertTrue(Math.abs(head.yRot)<.5F,"preening during delivery");
            state.grub=0;
            model.setupAnim(state);
            called|=upper.xRot<-.01F;
            preened|=Math.abs(head.yRot)>.5F;
        }
        assertTrue(called&&preened,"empty-billed birds should still call and preen");
        assertFalse(grub.visible);
    }

    @Test void drumChiselAndBoreWrapForwardButRestEasesBack() {
        // Drumming adds .45 per tick. The last chisel and bore ticks are 8/9 and 23/24, truncated to hundredths.
        assertEquals(.9F,WoodpeckerRenderer.strikePhase(.9F,.35F,0),1e-5F);
        assertEquals(.125F,WoodpeckerRenderer.strikePhase(.9F,.35F,.5F),1e-5F);
        assertEquals(.94F,WoodpeckerRenderer.strikePhase(.88F,0,.5F),1e-5F);
        assertEquals(.975F,WoodpeckerRenderer.strikePhase(.95F,0,.5F),1e-5F);
        assertEquals(.7F,WoodpeckerRenderer.strikePhase(.8F,.6F,.5F),1e-5F);
    }

    private float height(float clung,float fly,float hole) {
        state.clung=clung;
        state.fly=fly;
        state.hole=hole;
        model.setupAnim(state);
        return root.getChild("body").y;
    }

    // Woodpecker.ease() clamps at each tick, then the renderer interpolates between those samples.
    private static float progress(int frame,float rate) {
        int tick=frame/4;
        return Mth.lerp(frame%4*.25F,Math.min(1,tick*rate),Math.min(1,(tick+1)*rate));
    }

    @Test void landingOnBarkCannotDipBelowBothPoses() {
        float previous=WoodpeckerModel.FLY_Y;
        for(int frame=0;frame<=28;frame++) {
            float y=height(progress(frame,.18F),1-progress(frame,.16F),0);
            assertTrue(y<=previous+1e-5F&&y>=WoodpeckerModel.CLING_Y-1e-5F,"Landing at "+frame*.25F+" ticks, y="+y);
            previous=y;
        }
        assertEquals(WoodpeckerModel.CLING_Y,previous,1e-5F);
    }

    @Test void settlingIntoHoleStopsAtTheCavityFloor() {
        float previous=WoodpeckerModel.CLING_Y;
        for(int frame=0;frame<=24;frame++) {
            float y=height(1-progress(frame,.18F),0,progress(frame,.2F));
            assertTrue(y>=previous-1e-5F&&y<=WoodpeckerModel.HOLE_Y+1e-5F,"Settling at "+frame*.25F+" ticks, y="+y);
            previous=y;
        }
        assertEquals(WoodpeckerModel.HOLE_Y,previous,1e-5F);
    }

    @Test void perchStillFillsTheRemainderOfAnOrdinaryLanding() {
        assertEquals((WoodpeckerModel.FLY_Y+WoodpeckerModel.PERCH_Y)/2,height(0,.5F,0),1e-5F);
        assertEquals(WoodpeckerModel.PERCH_Y,height(0,0,0),1e-5F);
    }
}
