package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RedPandaRigTests {
    @Test void headFirstDescentKeepsFeetTowardBark() {
        var model=new RedPandaRenderer.Model(RedPandaRenderer.Model.layer().bakeRoot());
        var s=new RedPandaRenderer.State();
        s.climb=1;
        s.ageInTicks=2;
        model.setupAnim(s);
        assertEquals(-Math.PI/2,model.body.xRot,.001);
        assertTrue(model.frontR.xRot>.3F);
        assertEquals(model.frontR.xRot,model.rearL.xRot);
        assertEquals(-model.frontR.xRot,model.frontL.xRot);
        s.down=1;
        model.setupAnim(s);
        assertEquals(Math.PI,model.body.zRot,.001);
        assertEquals(-Math.PI/2,model.body.xRot,.001);
        s.climb=s.down=0;
        model.setupAnim(s);
        assertEquals(0,model.body.zRot);
        assertEquals(0,model.frontR.xRot);
    }

    private static float lowest(RedPandaRenderer.Model model,String path) {
        var point=new org.joml.Vector3f();
        float[] y={Float.NEGATIVE_INFINITY};
        model.body.visit(new com.mojang.blaze3d.vertex.PoseStack(),(pose,name,index,cube)->{
            if(!name.startsWith(path))return;
            for(var face:cube.polygons)for(var vertex:face.vertices()) {
                pose.pose().transformPosition(vertex.worldX(),vertex.worldY(),vertex.worldZ(),point);
                y[0]=Math.max(y[0],point.y*16);
            }
        });
        assertTrue(Float.isFinite(y[0]));
        return y[0];
    }

    @Test void bambooPauseRestsOnHindPawsThroughChewsAndInterruption() {
        var model=new RedPandaRenderer.Model(RedPandaRenderer.Model.layer().bakeRoot());
        var s=new RedPandaRenderer.State();
        for(int duration:new int[]{80,5}) {
            float amount=0;
            for(int tick=0;tick<duration+10;tick++) {
                float old=amount;
                amount=net.minecraft.util.Mth.approach(amount,tick<duration?1:0,.12F);
                s.meal=(old+amount)*.5F;
                s.ageInTicks=60.5F+tick;
                s.groundedMeal=s.meal>0;
                model.setupAnim(s);
                if(s.groundedMeal)assertEquals(24,lowest(model,"/rear"),.001F);
            }
            assertEquals(0F,s.meal);
            assertEquals(2.1F,model.rearR.y);
        }
    }

    @Test void brushClearsTheFloorWhileNibblingAndPausedFramesRepeat() {
        var model=new RedPandaRenderer.Model(RedPandaRenderer.Model.layer().bakeRoot());
        var s=new RedPandaRenderer.State();
        s.meal=1;
        s.groundedMeal=true;
        s.ageInTicks=72;
        for(int i=0;i<16;i++) {
            s.phase=i*net.minecraft.util.Mth.TWO_PI/16;
            model.setupAnim(s);
            float tip=lowest(model,"/tail");
            assertTrue(tip<24,"tail through ground");
            var jaw=model.muzzle.storePose();
            model.setupAnim(s);
            assertEquals(tip,lowest(model,"/tail"));
            assertEquals(jaw,model.muzzle.storePose());
        }
    }

    @Test void pawsTuckOnBranchAndMeetForBamboo() {
        var model=new RedPandaRenderer.Model(RedPandaRenderer.Model.layer().bakeRoot());
        var s=new RedPandaRenderer.State();
        s.rest=1;
        model.setupAnim(s);
        assertTrue(model.body.y>19&&model.frontR.xRot<-.9&&model.rearR.xRot>.9);
        float tail=model.tail.yRot;
        s.rest=0;
        s.meal=1;
        model.setupAnim(s);
        assertTrue(model.tail.yRot<tail&&model.body.xRot<-.5);
        assertEquals(model.frontR.xRot,model.frontL.xRot);
        float jaw=model.muzzle.y;
        s.ageInTicks=4;
        model.setupAnim(s);
        assertTrue(model.muzzle.y<jaw);
        s.meal=0;
        model.setupAnim(s);
        assertEquals(1.3F,model.muzzle.y);
        assertEquals(2.1F,model.rearR.y);
    }
}
