package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.ReefShark.Act;

import static org.junit.jupiter.api.Assertions.*;

class ReefSharkGlancePoseTests {
    @Test void returnToCruiseAfterHuntingDoesNotSuppressFutureGlances() {
        var motion=new ReefSharkMotion();
        motion.tick(Act.TELL,1);
        motion.tick(Act.STRIKE,1);
        for(int i=0;i<80;i++)motion.tick(Act.CRUISE,.5F);
        var s=new ReefSharkRenderState();
        s.weight=motion.weight;
        assertTrue(s.weight[Act.TELL.ordinal()]>0);
        var model=new ReefSharkModel(ReefSharkModel.createBodyLayer().bakeRoot(),false);
        model.setupAnim(s);
        float base=model.head().yRot;
        s.glance=1;
        model.setupAnim(s);
        assertEquals(.21F,model.head().yRot-base,1e-5);
    }

    @Test void adultLooksToEitherSideWithNoAttackOrChangeToTheStroke() {
        for(boolean pup:new boolean[]{false,true}) {
            var layer=pup?ReefSharkModel.createPupLayer():ReefSharkModel.createBodyLayer();
            var model=new ReefSharkModel(layer.bakeRoot(),pup);
            var s=new ReefSharkRenderState();
            for(var act:Act.values())for(int t=0;t<32;t++) {
                s.act=act;
                s.stroke=t*.3F;
                s.ageInTicks=t;
                s.turn=.4F;
                s.glance=0;
                s.tell=t==31?.25F:0;
                model.setupAnim(s);
                float head=model.head().yRot,jaw=model.jaw().xRot,tail=model.caudal().yRot,fin=model.pectoralL().zRot;
                boolean allowed=!pup&&s.tell==0&&(act==Act.CRUISE||act==Act.SHALLOWS||act==Act.GLIDE);
                for(float side:new float[]{-1F,.5F,1F}) {
                    s.glance=side;
                    model.setupAnim(s);
                    assertEquals(head+(allowed?.21F*side:0),model.head().yRot,1e-6);
                    assertEquals(fin-(allowed?.09F*Math.abs(side):0),model.pectoralL().zRot,1e-6);
                    assertEquals(jaw,model.jaw().xRot);
                    assertEquals(tail,model.caudal().yRot);
                }
            }
        }
    }
}
