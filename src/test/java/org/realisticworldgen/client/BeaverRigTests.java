package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.MobBehaviour.Doing;
import static org.junit.jupiter.api.Assertions.*;

class BeaverRigTests {
    private static BeaverModel rig() {return new BeaverModel(BeaverModel.createBodyLayer().bakeRoot());}

    @Test void strokeAndRudderFollowTheSwimmer() {
        var model=rig();
        var s=new BeaverRenderState();
        s.swim=1;
        s.ageInTicks=3;
        model.setupAnim(s);
        assertTrue(model.paws[2].xRot>model.paws[3].xRot+.7);
        assertTrue(model.paws[2].z>model.paws[3].z+1.5);
        assertTrue(model.tail.yRot>0&&model.paddle.yRot<0);
        s.ageInTicks=10;
        model.setupAnim(s);
        assertTrue(model.paws[2].xRot<model.paws[3].xRot-.7);
        float low=model.tail.xRot;
        s.slap=1;
        model.setupAnim(s);
        assertTrue(model.tail.xRot>low+.75);
        s.swim=s.slap=0;
        model.setupAnim(s);
        assertEquals(0,model.paws[2].xRot);
        assertEquals(4.6F,model.paws[3].z);
    }

    @Test void chewOnHaunchesAndPackOnAllFours() {
        var model=rig();
        var s=new BeaverRenderState();
        s.doing=Doing.GNAW;
        s.work=1;
        float min=0,max=0;
        for(int tick=0;tick<100;tick++) {
            s.phase=tick*.01F;
            model.setupAnim(s);
            assertTrue(model.chest.xRot<-.6&&model.paws[0].xRot<-.9);
            min=Math.min(min,model.muzzle.xRot);
            max=Math.max(max,model.muzzle.xRot);
        }
        assertTrue(max-min>.17F);
        s.doing=Doing.BUILD;
        model.setupAnim(s);
        assertTrue(model.chest.xRot>=0&&model.paws[0].xRot>-.4);
        s.isBaby=true;
        model.setupAnim(s);
        assertTrue(model.head.xScale>1&&model.paddle.zScale<1);
        s.isBaby=false;
        model.setupAnim(s);
        assertEquals(1,model.head.xScale);
        assertEquals(1,model.paddle.zScale);
    }
}
