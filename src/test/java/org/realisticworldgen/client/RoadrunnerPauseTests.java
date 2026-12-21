package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RoadrunnerPauseTests {
    private static Vector3f bill(RoadrunnerRenderer.Model m,RoadrunnerRenderer.State s) {
        m.setupAnim(s);
        var stack=new PoseStack();
        m.body.translateAndRotate(stack);
        m.neck.translateAndRotate(stack);
        m.head.translateAndRotate(stack);
        m.bill.translateAndRotate(stack);
        return stack.last().pose().transformDirection(new Vector3f(0,0,-1)).normalize();
    }

    @Test void looksBehindOnTheRidersSideWithTailStillRaised() {
        var m=new RoadrunnerRenderer.Model(RoadrunnerRenderer.Model.layer().bakeRoot());
        var s=new RoadrunnerRenderer.State();
        s.grounded=true;
        s.brake=1;
        assertTrue(bill(m,s).z<0);
        float tail=m.tail.xRot;
        for(int side:new int[]{-1,1}) {
            s.glance=side;
            for(int tick=0;tick<20;tick++) {
                s.ageInTicks=tick;
                var b=bill(m,s);
                assertTrue(b.z>.15F&&b.x*side<-.6F&&Math.abs(b.y)<.55F);
                assertEquals(tail,m.tail.xRot);
            }
        }
    }

    @Test void aFadingGlanceCannotOverrideWalkingRacingOrEscape() {
        var m=new RoadrunnerRenderer.Model(RoadrunnerRenderer.Model.layer().bakeRoot());
        var s=new RoadrunnerRenderer.State();
        s.yRot=18;
        for(int mode=0;mode<4;mode++) {
            s.grounded=mode!=2;
            s.brake=mode==0?0:1;
            s.run=mode==1?1:0;
            s.spread=mode==3?.2F:0;
            s.glance=0;
            var expected=bill(m,s);
            s.glance=1;
            assertEquals(expected,bill(m,s));
        }
    }
}
