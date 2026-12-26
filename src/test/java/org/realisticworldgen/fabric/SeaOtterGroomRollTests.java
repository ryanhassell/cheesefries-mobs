package org.realisticworldgen.fabric;

import net.minecraft.util.Mth;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.SeaOtterModel;
import org.realisticworldgen.client.SeaOtterRenderState;

import static org.junit.jupiter.api.Assertions.*;

class SeaOtterGroomRollTests {
    @Test void completedTurnCannotSubmergeTheFaceBetweenFrames() {
        for(boolean baby:new boolean[]{false,true})for(int sign:new int[]{-1,1}) {
            var root=(baby?SeaOtterModel.createPupLayer():SeaOtterModel.createBodyLayer()).bakeRoot();
            var model=new SeaOtterModel(root);
            var s=new SeaOtterRenderState();
            s.isBaby=baby;
            s.rollSide=sign;
            s.back=1;
            var look=new SeaOtter.Look();
            for(int i=1;i<=70;i++) {
                look.phase=(int)(i/70F*100)/100F;
                look.tickRoll(true,false);
                s.groom=1;
                s.groomPhase=look.rollPhase(1);
                model.setupAnim(s);
                if(i==35)assertEquals(0,Mth.wrapDegrees(root.getChild("body").zRot*Mth.RAD_TO_DEG),.01F);
            }
            look.phase=0;
            look.tickRoll(false,false);
            for(int i=0;i<=12;i++) {
                float p=i/12F;
                s.groom=1-.08F*p;
                s.groomPhase=look.rollPhase(p);
                model.setupAnim(s);
                assertEquals(0,Mth.wrapDegrees(root.getChild("body").zRot*Mth.RAD_TO_DEG-180),.01F);
            }
        }
    }

    @Test void seeingAnAlreadyFinishedRollDoesNotStartAnotherOne() {
        var look=new SeaOtter.Look();
        look.phase=.72F;
        look.tickRoll(true,false);
        for(int i=0;i<28;i++) {
            look.phase+=.01F;
            look.tickRoll(true,false);
            assertTrue(look.rollPhase(0)>=.66F);
            assertTrue(look.rollPhase(1)>=.66F);
        }
    }

    @Test void restartDoesNotReverseAClosingTurnAndMatchesTheNextStroke() {
        for(int gap=0;gap<=10;gap++) {
            var look=new SeaOtter.Look();
            for(int i=0;i<=54;i++) {
                look.phase=i/100F;
                look.tickRoll(true,false);
            }
            look.phase=0;
            for(int i=0;i<gap;i++)look.tickRoll(false,false);
            for(int i=1;i<=40;i++) {
                look.phase=i/70F;
                look.tickRoll(true,false);
                if(i<=20) {
                    float start=look.rollPhase(0),end=look.rollPhase(1);
                    assertTrue(start>=.54F&&end>=start||start<=.34F&&end<=.34F);
                }
                if(i>=25)assertEquals(look.phase,look.rollPhase(1),.00001F);
            }
        }
    }

    @Test void boardingClearsBothEndsEvenIfTheOldActionIsStillVisible() {
        var look=new SeaOtter.Look();
        for(int i=0;i<=50;i++) {
            look.phase=i/100F;
            look.tickRoll(true,false);
        }
        look.tickRoll(true,true);
        assertEquals(0,look.rollPhase(0));
        assertEquals(0,look.rollPhase(1));
        assertEquals(.5F,look.phase);
        look.tickRoll(false,false);
        assertEquals(0,look.rollPhase(1));
    }

    @Test void interruptionSettlesToTheNearerSideWithoutRunningTheClockBackwardThroughAFullTurn() {
        for(int stop=34;stop<=66;stop++) {
            var look=new SeaOtter.Look();
            for(int i=0;i<=stop;i++) {
                look.phase=i/100F;
                look.tickRoll(true,false);
            }
            look.phase=0;
            for(int i=0;i<9;i++) {
                look.tickRoll(false,false);
                float start=look.rollPhase(0),end=look.rollPhase(1);
                assertTrue(Math.abs(end-start)<=.02001F);
                if(stop<50)assertTrue(end<=start);
                else if(start>=.5F)assertTrue(end>=start);
            }
            assertTrue(look.rollPhase(1)<=.34F||look.rollPhase(1)>=.66F);
            assertEquals(0,look.phase(.5F));
        }
    }
}
