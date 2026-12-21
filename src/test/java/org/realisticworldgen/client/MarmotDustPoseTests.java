package org.realisticworldgen.client;

import net.minecraft.client.model.geom.ModelPart;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Marmot;

import static org.junit.jupiter.api.Assertions.*;

class MarmotDustPoseTests {
    private static final class Rig {
        final MarmotRenderState state=new MarmotRenderState();
        final MarmotModel model;
        final ModelPart body,head,tail;
        Rig(boolean pup) {
            state.isBaby=pup;
            var root=(pup?MarmotModel.createYoungLayer():MarmotModel.createBodyLayer()).bakeRoot();
            model=new MarmotModel(root,pup);
            body=root.getChild("body");head=body.getChild("head");tail=body.getChild("tail");
        }
        void pose(float ticks) {state.dustAge=ticks;model.setupAnim(state);}
        void unchanged() {
            pose(0);
            var h=head.storePose();
            var t=tail.storePose();
            pose(4);
            assertEquals(h,head.storePose());
            assertEquals(t,tail.storePose());
        }
    }

    @Test void shakeTravelsFromHeadToTailAndLeavesFeetPlanted() {
        var r=new Rig(false);
        r.pose(0);
        var head=r.head.storePose();
        var tail=r.tail.storePose();
        var foot=r.body.getChild("leg_fl").storePose();
        r.pose(4);
        assertTrue(r.head.zRot<-.25F);
        assertTrue(r.tail.yRot>.30F);
        for(int i=1;i<=Marmot.DUST_TICKS*4;i++) {
            r.pose(i*.25F);
            assertEquals(foot,r.body.getChild("leg_fl").storePose());
            assertTrue(Math.abs(r.head.zRot)<=.30F&&Math.abs(r.tail.yRot)<=.47F);
        }
        assertEquals(head,r.head.storePose());
        assertEquals(tail,r.tail.storePose());
    }

    @Test void warningBurrowLookoutGrazeAndEscapeWin() {
        new Rig(true).unchanged();
        for(var work:Marmot.Work.values()) if(work!=Marmot.Work.IDLE) {
            var r=new Rig(false);
            r.state.work=work;
            r.unchanged();
        }
        var r=new Rig(false);
        r.state.warningAge=5;r.unchanged();
        r.state.warningAge=0;r.state.sink=.01F;r.unchanged();
        r.state.sink=0;r.state.stand=.1F;r.unchanged();
        r.state.stand=0;r.state.walkAnimationSpeed=.1F;r.unchanged();
        r.state.walkAnimationSpeed=.8F;r.unchanged();
    }
}
