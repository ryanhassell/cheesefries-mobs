package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LemurAlarmPoseTests {
    private static Vector3f tip(RingTailedLemurRenderer.Model m) {
        var stack=new PoseStack();
        m.body.translateAndRotate(stack);
        m.flag.translateAndRotate(stack);
        m.tail.translateAndRotate(stack);
        m.tip.translateAndRotate(stack);
        return stack.last().pose().transformPosition(new Vector3f(0,0,9F/16));
    }

    @Test void sweepsAboveTheBackWithoutChangingFootfalls() {
        var model=new RingTailedLemurRenderer.Model(RingTailedLemurRenderer.Model.layer().bakeRoot());
        var s=new RingTailedLemurRenderer.State();
        for(int phase=0;phase<4;phase++)for(int walking=0;walking<2;walking++) {
            s.phase=phase*1.57F;
            s.walkAnimationSpeed=walking;
            float left=0,right=0;
            Vector3f last=null;
            for(int frame=0;frame<=100;frame++) {
                float t=frame*.5F;
                s.ageInTicks=t;
                s.walkAnimationPos=t*.48F;
                s.signal=0;
                model.setupAnim(s);
                var feet=new float[4];
                for(int i=0;i<4;i++)feet[i]=model.legs[i].xRot;
                s.signal=Math.min(1,Math.min(t/8,(50-t)/10));
                model.setupAnim(s);
                for(int i=0;i<4;i++)assertEquals(feet[i],model.legs[i].xRot);
                var point=tip(model);
                if(last!=null)assertTrue(last.distance(point)<.22F,"discontinuous sweep");
                last=point;
                if(s.signal==1) {
                    assertTrue(point.y<0&&point.z>0,"flag should clear the back");
                    left=Math.min(left,point.x);
                    right=Math.max(right,point.x);
                }
            }
            assertTrue(left<-.2F&&right>.2F,"signal on both sides");
            assertEquals(0,model.flag.zRot,.0001);
        }
    }

    @Test void aLateSignalCannotRaiseTheTailUnderASeatedBody() {
        var model=new RingTailedLemurRenderer.Model(RingTailedLemurRenderer.Model.layer().bakeRoot());
        var s=new RingTailedLemurRenderer.State();
        s.sit=1;
        s.ageInTicks=4;
        model.setupAnim(s);
        var baseline=tip(model);
        s.signal=1;
        model.setupAnim(s);
        assertEquals(baseline,tip(model));
        for(int tick=1;tick<=8;tick++) {
            s.sit=Math.max(0,1-tick*.13F);
            s.signal=tick*.125F;
            s.ageInTicks++;
            model.setupAnim(s);
            assertTrue(tip(model).y<1.5F);
        }
    }
}
