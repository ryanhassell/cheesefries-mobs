package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelPart;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.ElephantRenderState.Pose;

import static org.junit.jupiter.api.Assertions.*;

class ElephantTrunkTests {
    @Test void tipFollowsTwoLinksAndScrapesOnlyDuringTheDig() {
        for(boolean calf:new boolean[]{false,true}) {
            ModelPart root=(calf?ElephantModel.createCalfLayer():ElephantModel.createBodyLayer()).bakeRoot();
            var tip=root.getChild("head").getChild("tr1").getChild("tr2").getChild("tr3");
            float rest=tip.xRot;
            var model=new ElephantModel(root);
            var s=new ElephantRenderState();
            s.isBaby=calf;
            s.individual=ElephantModel.REF_INDIVIDUAL;
            for(int i=0;i<=80;i++) {
                float t=i*(float)Math.PI*2/80;
                s.ageInTicks=i;
                s.pose=Pose.IDLE;
                model.setupAnim(s);
                float loose=rest-(calf?0:.593F);
                assertEquals(loose+.07*Math.sin(t-1.8),tip.xRot,.0001);
                s.pose=Pose.WALK;
                s.walkAnimationPos=t/ElephantModel.walkRate(calf);
                model.setupAnim(s);
                assertEquals(loose+.08*Math.sin(t-1.6),tip.xRot,.0001);
                s.pose=Pose.DIG;
                s.digPhase=i/80F;
                model.setupAnim(s);
                double phase=s.digPhase;
                double scrape=phase>.2&&phase<.8?Math.sin((phase-.2)/.6*Math.PI*4):0;
                assertEquals(rest+scrape*.06,tip.xRot,.0001);
            }
        }
    }
}
