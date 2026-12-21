package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.mob.MobBehaviour.Doing;
import static org.junit.jupiter.api.Assertions.*;

class BeaverPeekRigTests {
    private final BeaverModel model=new BeaverModel(BeaverModel.createBodyLayer().bakeRoot());
    private final BeaverRenderState s=new BeaverRenderState();

    @Test void branchShrinksAcrossSixBitesAndStaysInTheMouth() {
        for(boolean kit:new boolean[]{false,true})for(int water=0;water<=1;water++) {
            s.isBaby=kit;
            s.doing=Doing.BROWSE;
            s.swim=water;
            s.work=1;
            float length=1,max=0;
            for(int t=0;t<=100;t++) {
                s.phase=t*.01F;
                s.ageInTicks=t*3;
                model.setupAnim(s);
                assertTrue(s.twig());
                var grip=model.woodGrip();
                var pose=new PoseStack();
                for(var joint:grip)joint.translateAndRotate(pose);
                var center=pose.last().pose().transformPosition(new Vector3f(0,2/16F,-3.85F/16));
                var jaw=new PoseStack();
                for(var joint:model.snout())joint.translateAndRotate(jaw);
                var lip=jaw.last().pose().transformPosition(new Vector3f(0,1.76F/16,-3.5F/16));
                assertTrue(center.distance(lip)<.005F);
                assertTrue(grip[4].xScale<=length);
                length=grip[4].xScale;
                assertEquals(.4F,grip[4].zScale);
                assertTrue(model.paws[0].xRot<-.9F);
                max=Math.max(max,model.muzzle.xRot);
            }
            assertEquals(.42F,length,.001F);
            assertTrue(max>.18F);
        }
    }

    @Test void interruptedBySlapWorkOrHauling() {
        s.doing=Doing.BROWSE;
        model.setupAnim(s);
        assertEquals(5,model.woodGrip().length);
        s.slap=.52F;
        model.setupAnim(s);
        assertFalse(s.twig());
        assertEquals(4,model.woodGrip().length);
        s.slap=0;
        s.haul=.6F;
        assertFalse(s.twig());
        s.haul=0;
        for(var doing:new Doing[]{Doing.GNAW,Doing.BUILD,Doing.THREAT,Doing.IDLE}) {
            s.doing=doing;
            model.setupAnim(s);
            assertFalse(s.twig());
            assertArrayEquals(model.snout(),model.woodGrip());
        }
    }

    @Test void branchIsNeverAConstructionLoadOrKitMeal() {
        s.doing=Doing.BROWSE;
        s.meal=10;
        assertTrue(s.twig());
        assertEquals(-1,s.sharingTime());
        assertEquals(0,s.haul);
        s.isBaby=true;
        assertEquals(-1,s.sharingTime());
    }
}
