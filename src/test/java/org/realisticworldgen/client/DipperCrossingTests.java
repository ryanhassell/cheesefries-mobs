package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.bird.BirdFlight.Phase;
import org.realisticworldgen.fabric.bird.BirdMotion;
import org.realisticworldgen.fabric.fauna.Dipper;
import org.realisticworldgen.fabric.fauna.PerchBird;

import static org.junit.jupiter.api.Assertions.*;

class DipperCrossingTests {
    private final BirdMotion motion=new BirdMotion();
    private final Dipper.Crossing crossing=new Dipper.Crossing();
    private final DipperModel model=new DipperModel(DipperModel.createBodyLayer().bakeRoot(),false);
    private boolean air;
    private float wet;
    private int age=100;

    private void tick(Phase phase,boolean supported,float under) {
        age++;
        air=phase!=Phase.GROUNDED;
        wet=under;
        motion.tick(air,supported,phase);
        crossing.tick(air,under,motion.launch);
    }

    private DipperRenderState frame(float p) {
        var s=new DipperRenderState();
        s.ageInTicks=age+p;
        DipperRenderer.fill(s,air,wet,0,PerchBird.Act.NONE,0,p,false,motion.launch(p),motion.land(p),
                false,false,0,s.ageInTicks,.31F);
        DipperRenderer.settle(s,crossing,p);
        model.setupAnim(s);
        return s;
    }

    @Test void shortDescentToRockOrDiveSettlesFromTheLastRenderedFlightPose() {
        var body=model.root().getChild("body");
        for(boolean rock:new boolean[]{true,false}) {
            for(int i=0;i<16;i++)tick(Phase.CRUISE,false,0);
            for(int i=0;i<6;i++)tick(Phase.DESCEND,false,0);
            assertEquals(.51F,motion.land,.0001F);
            assertEquals(1,frame(1).fly);
            float y=body.y,arm=body.getChild("wing_left").zRot;
            tick(Phase.GROUNDED,rock,0);
            frame(0);
            assertEquals(y,body.y,.0001F);
            assertEquals(arm,body.getChild("wing_left").zRot,.0001F);
            for(int i=0;i<4;i++) {
                if(i>0)tick(Phase.GROUNDED,rock,rock?0:Math.max(0,i-1)*.09F);
                for(int n=1;n<=6;n++) {
                    frame(n/6F);
                    assertEquals(y,body.y,.36F);
                    y=body.y;
                }
            }
            assertEquals(0,frame(1).fly);
        }
    }

    @Test void waterExitWithoutGroundLaunchOpensOnceAndNeverCarriesIntoAProbe() {
        tick(Phase.GROUNDED,false,.3F);
        for(int i=0;i<4;i++) {
            tick(Phase.CLIMB,false,0);
            assertEquals(0,motion.launch);
            if(i==0)assertEquals(0,frame(0).fly);
            assertTrue(frame(.25F).fly<frame(.75F).fly);
        }
        assertEquals(1,frame(1).fly);
        tick(Phase.GROUNDED,false,1);
        assertEquals(0,frame(0).fly);
    }

    @Test void normalLaunchAndEarlyCancellationUseOnlyTheOpeningAlreadyReached() {
        for(int ticks:new int[]{3,7,15}) {
            for(int i=0;i<6;i++)tick(Phase.GROUNDED,true,0);
            for(int i=0;i<ticks;i++) {
                tick(Phase.CLIMB,false,0);
                if(i==0)assertEquals(0,frame(0).fly);
                for(int n=1;n<=6;n++) {
                    float p=n/6F;
                    assertEquals(KingfisherRenderer.flyBlend(true,motion.launch(p),0),frame(p).fly,.00001F);
                }
            }
            float last=frame(1).fly;
            for(int i=0;i<4;i++) {
                tick(Phase.GROUNDED,true,0);
                assertEquals(last,frame(0).fly,.00001F);
                float end=frame(1).fly;
                assertTrue(end<=last);
                assertEquals(end,frame(1).fly);
                last=end;
            }
            assertEquals(0,last);
        }
    }
}
