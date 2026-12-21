package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Manatee;
import static org.junit.jupiter.api.Assertions.*;

class ManateeSlipPoseTests {
    @Test void bothAgesRollAndRecoverOnTheExistingDuckClock() {
        for(boolean calf:new boolean[]{false,true}) {
            var root=(calf?ManateeModel.createCalfLayer():ManateeModel.createBodyLayer()).bakeRoot();
            var model=new ManateeModel(root);
            var body=root.getChild("body");
            var state=new ManateeRenderState();
            state.calf=state.isBaby=calf;
            state.pose=Manatee.Pose.DUCK;
            float previous=0;
            for(int t=0;t<=Manatee.DUCK_TICKS;t++) {
                state.phase=t/(float)Manatee.DUCK_TICKS;
                state.ageInTicks=t;
                model.setupAnim(state);
                assertTrue(Math.abs(body.zRot-previous)<.03F);
                if(t==25)assertEquals(.45F,body.zRot,.001F);
                if(t==75)assertEquals(-.45F,body.zRot,.001F);
                previous=body.zRot;
            }
            assertEquals(0,previous,.001F);
            state.pose=Manatee.Pose.RISE;
            state.phase=.25F;
            model.setupAnim(state);
            assertEquals(0,body.zRot,.001F);
        }
    }
}
