package org.realisticworldgen.client;

import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.BirdFlock.Mode;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

final class FlockTurnTests {
    @Test void hangingAndStreamingSwiftletsNeedNoPrediction() {
        check(true,Mode.ROOST,false);
        check(true,Mode.STREAM,false);
    }

    @Test void swiftletBankingKeepsItsSignedTurn() {
        check(true,Mode.WHEEL,true);
        check(true,Mode.FEED,true);
    }

    @Test void groundAndRoostBuntingsSkipPredictionEvenWhenHoppingOrTwitching() {
        assertTrue(check(false,Mode.FEED,false));
        assertTrue(check(false,Mode.ROOST,false));
    }

    @Test void flyingBuntingsKeepBothBankDirections() {
        check(false,Mode.WHEEL,true);
        check(false,Mode.STREAM,true);
    }

    private static boolean check(boolean swift,Mode mode,boolean predict) {
        var s=new FlockRenderState();
        s.mode=mode;s.seed=847;s.fx=.6F;s.fz=-.8F;s.speed=.15F;s.turn=.05F;
        float[] out=new float[FlockDraw.SIZE],ahead=out.clone(),expected=out.clone();
        boolean partial=false,left=false,right=false;
        for(var face:Direction.values())for(int i=0;i<40;i++) {
            s.face=face;s.ageInTicks=17.25F+i*3.5F;
            place(s,i,s.ageInTicks,out);
            partial|=out[FlockDraw.FLY]>0&&out[FlockDraw.FLY]<1;
            Arrays.fill(ahead,Float.NaN);
            float actual=swift?SwiftletFlockModel.memberTurn(s,i,out,ahead):BuntingFlockModel.memberTurn(s,i,out,ahead);
            if(predict) {
                place(s,i,s.ageInTicks+3F,expected);
                float turn=SwiftletFlockModel.turn(expected[FlockDraw.YAW]-out[FlockDraw.YAW]);
                assertEquals(swift?turn:-turn,actual);
                assertArrayEquals(expected,ahead);
                left|=turn<0;right|=turn>0;
            } else {
                assertEquals(0F,actual);
                for(float v:ahead)assertTrue(Float.isNaN(v));
            }
        }
        if(predict&&mode!=Mode.FEED)assertTrue(left&&right);
        return partial;
    }

    private static void place(FlockRenderState s,int i,float time,float[] target) {
        FlockDraw.place(s.mode,s.seed,i,time,s.fx,s.fz,s.speed,s.turn,s.patchSide,s.face,target);
        FlockDraw.toModel(target);
    }
}
