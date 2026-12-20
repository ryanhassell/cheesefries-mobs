package org.realisticworldgen.fabric;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.Whale.Work.*;
import static org.realisticworldgen.fabric.WhaleDisplay.*;

class WhaleDisplayTests {
    @Test void onlyInterpolateWithinOneActivity() {
        var display=new WhaleDisplay();
        assertEquals(.3F,display.phase(CRUISE,.3F,.25F));
        display.tick(CRUISE,.3F,0);
        display.tick(CRUISE,.7F,0);
        assertEquals(.4F,display.phase(CRUISE,.7F,.25F),.0001F);
        assertEquals(.02F,display.phase(RISE,.02F,0));
        display.tick(RISE,.02F,0);
        assertEquals(.02F,display.phase(RISE,.02F,0));
        assertSame(Release.NONE,display.release(RISE,.5F));
    }

    @Test void captureTheActualRollEvenBeforeTheNextAnimationTick() {
        var display=new WhaleDisplay();
        display.tick(ROLL,.18F,.48F);
        assertSame(Release.NONE,display.release(ROLL,1));
        var edge=display.release(RISE,.5F);
        assertEquals(.48F,edge.amount(ROLL));
        assertEquals(0,edge.amount(BREACH));
        assertEquals(.18F,edge.phase());
        display.tick(RISE,.01F,.45F);
        assertEquals(edge,display.release(RISE,0));
        assertEquals(.01F,display.phase(RISE,.01F,0));
    }

    @Test void theHeldPoseFadesAcrossOtherActivitiesWithoutRestarting() {
        for(var from:new Whale.Work[]{ROLL,BREACH}) {
            var display=new WhaleDisplay();
            display.tick(from,.34F,1);
            float last=1;
            for(int i=0;i<SETTLE;i++) {
                var work=i<4?RISE:i<9?BLOW:LUNGE;
                display.tick(work,i*.04F,0);
                assertEquals(last,display.release(work,0).weight(),.00001);
                for(int frame=1;frame<=4;frame++) {
                    var pose=display.release(work,frame*.25F);
                    assertEquals(from,pose.work());
                    assertEquals(.34F,pose.phase());
                    assertTrue(pose.weight()<last&&last-pose.weight()<=.025F);
                    last=pose.weight();
                }
            }
            assertEquals(0,last);
            display.tick(CRUISE,.82F,0);
            assertSame(Release.NONE,display.release(CRUISE,.5F));
        }
    }

    @Test void anotherWhaleAndTheNextDisplayHaveNoResidualBank() {
        var interrupted=new WhaleDisplay();
        interrupted.tick(ROLL,.45F,1);
        interrupted.tick(CRUISE,0,.97F);
        assertEquals(1,interrupted.release(CRUISE,0).amount(ROLL));
        var other=new WhaleDisplay();
        other.tick(CRUISE,0,0);
        assertSame(Release.NONE,other.release(CRUISE,0));
        interrupted.tick(ROLL,.01F,.94F);
        assertSame(Release.NONE,interrupted.release(ROLL,0));
        interrupted.tick(BLOW,.01F,.91F);
        assertEquals(.01F,interrupted.release(BLOW,0).phase());
    }
}
