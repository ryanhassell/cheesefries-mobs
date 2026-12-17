package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Lion;

import static org.junit.jupiter.api.Assertions.*;

class LionInstallTests {
    @Test void onlyTheMaleHasAManeAndAllPosesBindToEachLayer() {
        for(int form=0;form<3;form++) {
            boolean cub=form==2,male=form==1;
            var root=(cub?LionModel.cub():male?LionModel.male():LionModel.lioness()).bakeRoot();
            var trunk=root.getChild(cub?"body":"chest");
            assertEquals(male,trunk.hasChild("cape"));
            assertEquals(male,trunk.getChild("neck").hasChild("collar"));
            var model=new LionModel(root,cub);
            for(var work:Lion.Work.values()) {
                var state=new LionRenderState();
                state.isBaby=cub;state.male=male;
                state.pose=LionRenderState.Pose.valueOf(work.name());
                state.phase=.45F;
                model.setupAnim(state);
            }
        }
    }

    @Test void roarOpensTheJawAndIdleResetsIt() {
        var root=LionModel.male().bakeRoot();
        var model=new LionModel(root,false);
        var jaw=root.getChild("chest").getChild("neck").getChild("head").getChild("jaw");
        var state=new LionRenderState();
        state.male=true;
        state.phase=.45F;
        model.setupAnim(state);
        float rest=jaw.xRot;
        state.pose=LionRenderState.Pose.ROAR;
        model.setupAnim(state);
        assertTrue(Math.abs(jaw.xRot-rest)>.12F);
        state.pose=LionRenderState.Pose.IDLE;
        model.setupAnim(state);
        assertEquals(rest,jaw.xRot,.001F);
    }
}
