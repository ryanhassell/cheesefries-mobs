package org.realisticworldgen.fabric;

import java.util.UUID;
import net.minecraft.util.Mth;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.WhaleModel;
import org.realisticworldgen.client.WhaleRenderState;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.mob.SwimMotion;

import static org.junit.jupiter.api.Assertions.*;

class WhaleCalfStrokePoseTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final UUID YOUNG=new UUID(0x9F00000000000000L,4),ADULT=new UUID(0x1F00000000000000L,7);
    private static void tick(SwimMotion m) {
        m.strokeO=m.stroke;
        m.stroke+=m.rate(m.effort);
        if(m.stroke>1000) {
            m.stroke-=150*Mth.TWO_PI;
            m.strokeO-=150*Mth.TWO_PI;
        }
    }

    private static float visible(SwimMotion m,UUID id) {
        return m.stroke+MobAnimations.individualPhase(id);
    }

    @Test void bothTickOrdersConvergeAcrossWrapWithOppositeIndividualSeeds() {
        for(int lag:new int[]{0,1})for(float effort:new float[]{.4F,.75F,1}) {
            var echo=new WhaleCalfStroke();
            var calf=Whale.Swim.motion();
            var adult=Whale.Swim.motion();
            calf.effort=adult.effort=effort;
            adult.stroke=calf.stroke=997;
            for(int i=0;i<270;i++) {
                tick(calf);
                if(lag==0)tick(adult);
                float before=adult.stroke;
                echo.match(calf,YOUNG,adult,ADULT,lag);
                assertEquals(before,adult.stroke);
                if(lag==1)tick(adult);
                float step=calf.stroke-calf.strokeO;
                assertTrue(step>0&&step<=calf.rate(effort)+.0281F);
                assertEquals((calf.stroke+calf.strokeO)*.5F,calf.stroke(.5F),.0001F);
                if(i>230) {
                    float diff=visible(adult,ADULT)-visible(calf,YOUNG)-4*adult.rate(effort);
                    assertEquals(0,Mth.wrapDegrees(diff*Mth.RAD_TO_DEG),.06);
                }
            }
        }
    }

    @Test void releaseAtAnyPhaseCoastsBackToNormalWithoutReversing() {
        for(int cut:new int[]{1,6,18,63,150})for(float effort:new float[]{0,.6F,1}) {
            var echo=new WhaleCalfStroke();
            var calf=Whale.Swim.motion();
            var adult=Whale.Swim.motion();
            calf.effort=adult.effort=effort;
            float correction=0;
            for(int t=0;t<cut+10;t++) {
                tick(calf);
                tick(adult);
                if(t<cut)echo.match(calf,YOUNG,adult,ADULT,0);
                else echo.release(calf);
                float advance=calf.stroke-calf.strokeO;
                assertTrue(advance>0);
                float now=advance-calf.rate(effort);
                assertTrue(Math.abs(now-correction)<.0051);
                if(t>=cut+6)assertEquals(0,now,.00001);
                correction=now;
            }
        }
    }

    @Test void theBakedTailAndFlippersRepeatTheAdultFourTicksLater() {
        var echo=new WhaleCalfStroke();
        var calf=Whale.Swim.motion();
        var adult=Whale.Swim.motion();
        calf.effort=adult.effort=.9F;
        var root=WhaleModel.createBodyLayer().bakeRoot();
        var model=new WhaleModel(root);
        var body=root.getChild("body");
        var flukes=body.getChild("mid").getChild("stock").getChild("peduncle").getChild("flukes");
        var pec=body.getChild("pec_left");
        var pose=new WhaleRenderState();
        float[] tail=new float[280],wing=new float[280];
        for(int i=0;i<280;i++) {
            tick(adult);
            tick(calf);
            echo.match(calf,YOUNG,adult,ADULT,0);
            pose.effort=.9F;
            pose.ageScale=1;
            pose.individual=MobAnimations.individual(ADULT);
            pose.stroke=adult.stroke(.5F);
            model.setupAnim(pose);
            tail[i]=flukes.xRot;
            wing[i]=pec.yRot;
            if(i<165)continue;
            pose.ageScale=.5F;
            pose.individual=MobAnimations.individual(YOUNG);
            pose.stroke=calf.stroke(.5F);
            model.setupAnim(pose);
            assertEquals(tail[i-4],flukes.xRot,.001);
            assertEquals(wing[i-4],pec.yRot,.001);
        }
    }
}
