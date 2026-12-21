package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.UUID;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.mob.MobAnimations;
import org.realisticworldgen.fabric.Orca;
import org.realisticworldgen.fabric.mob.SwimMotion;
import org.realisticworldgen.fabric.mob.WashFloeGoal;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.Orca.Work.*;

class OrcaLineStrokeTests {
    private static final int FORM=WashFloeGoal.LINE_TICKS/2+1;
    private static final float BEAT=Mth.TWO_PI/33;
    private static final UUID ID=new UUID(1L<<62,13);

    private static float tick(SwimMotion s,UUID id,long now,float blend,boolean line) {
        s.strokeO=s.stroke;
        s.stroke+=s.rate(s.effort);
        if(s.stroke>1000) {
            s.stroke-=Mth.TWO_PI*150;
            s.strokeO-=Mth.TWO_PI*150;
        }
        float start=s.strokeO;
        float next=Orca.Swim.lineStroke(s,id,now,blend,line);
        assertEquals(start,s.strokeO);
        assertTrue(s.stroke-start>.069F&&s.stroke-start<.301F);
        return next;
    }

    @Test void evenSlowSwimmersMeetThePodBeforeTheShortestRunUpEnds() {
        var frame=new OrcaRenderState();
        frame.work=LINE;
        long start=(1L<<42)+19;
        for(float effort:new float[]{0,.3F,1}) for(int i=0;i<64;i++) {
            var s=Orca.Swim.motion();
            var id=new UUID((long)i<<58,33);
            s.stroke=998;
            s.effort=effort;
            float blend=0;
            for(int k=1;k<=FORM+WashFloeGoal.RUN_TICKS;k++) {
                long now=start+k;
                blend=tick(s,id,now,blend,true);
                if(k<FORM) continue;
                frame.swim(s.stroke,MobAnimations.individual(id),blend);
                float gap=frame.stroke-Math.floorMod(now,33)*BEAT;
                assertEquals(0,Mth.wrapDegrees(gap*Mth.RAD_TO_DEG),.02F);
                assertEquals(1,blend);
            }
        }
    }

    @Test void aCancelledLineReturnsToActualSpeedWithoutRewinding() {
        for(int stop:new int[]{1,4,8,24,FORM}) for(float effort:new float[]{0,1}) {
            var s=Orca.Swim.motion();
            s.effort=effort;
            float blend=0;
            for(int t=1;t<=stop;t++)blend=tick(s,ID,t,blend,true);
            for(int t=1;t<=8;t++){
                float next=tick(s,ID,stop+t,blend,false);
                assertTrue(next<=blend);
                blend=next;
            }
            assertEquals(0,blend);
            assertEquals(s.rate(effort),s.stroke-s.strokeO,.00001F);
        }
    }

    private final OrcaModel model=new OrcaModel(OrcaModel.createBodyLayer().bakeRoot());
    private final OrcaRenderState frame=new OrcaRenderState();

    private Vector3f blade(Orca.Work work,float stroke,float personal,float blend) {
        frame.work=work;
        frame.swim(stroke,personal,blend);
        model.setupAnim(frame);
        var stack=new PoseStack();
        var part=model.root();
        for(String child:new String[]{"body","mid","tail","stock","fluke_right"}) {
            part=part.getChild(child);
            part.translateAndRotate(stack);
        }
        return stack.last().pose().transformPosition(-6/16F,0,6/16F,new Vector3f());
    }

    @Test void workPacketsBetweenPoseTicksNeverSnapTheBankOrFlukes() {
        frame.effort=1;
        for(float size:new float[]{1,.5F}) for(float turn:new float[]{-1,0,1}) {
            frame.ageScale=size;
            frame.isBaby=size<1;
            frame.turn=turn;
            for(int i=0;i<16;i++) for(float blend:new float[]{0,.125F,.5F,1}) {
                float personal=i/16F;
                var before=blade(CRUISE,3.1F,personal,blend);
                var during=blade(LINE,3.1F,personal,blend);
                var after=blade(RISE,3.1F,personal,blend);
                assertEquals(0,before.distance(during),.00001F);
                assertEquals(0,during.distance(after),.00001F);
            }
        }
    }

    @Test void aSettledPodActuallyBeatsTogetherThroughTheRun() {
        frame.dash=1;
        var a=Orca.Swim.motion();
        var b=Orca.Swim.motion();
        var other=new UUID(-1,77);
        b.effort=1;
        b.stroke=3;
        float wa=0,wb=0;
        for(int t=1;t<=FORM+WashFloeGoal.RUN_TICKS;t++) {
            wa=tick(a,ID,t,wa,true);
            wb=tick(b,other,t,wb,true);
            if(t<=FORM) continue;
            for(float f:new float[]{0,.5F,1}) {
                frame.turn=-1;
                var left=blade(LINE,a.stroke(f),MobAnimations.individual(ID),wa);
                frame.turn=1;
                var right=blade(LINE,b.stroke(f),MobAnimations.individual(other),wb);
                assertEquals(0,left.distance(right),.0001F);
            }
        }
    }

    @Test void partialFormationKeepsTheTurnAndClearsShallowWater() {
        frame.floorDistance=0;
        frame.turn=1;
        frame.pitch=.35F;
        frame.effort=1;
        var point=new Vector3f();
        var stack=new PoseStack();
        var body=model.root().getChild("body");
        for(float size:new float[]{1,.5F}) {
            frame.ageScale=size;
            frame.isBaby=size<1;
            float previous=Float.POSITIVE_INFINITY;
            for(int i=0;i<=8;i++) {
                blade(LINE,2.3F,.75F,i/8F);
                assertTrue(body.yRot<previous);
                previous=body.yRot;
                model.root().visit(stack,(pose,path,index,cube)->{
                    for(var face:cube.polygons) for(var v:face.vertices()) {
                        pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                        assertTrue(point.y<=1.501F,path);
                    }
                });
            }
            assertEquals(0,previous,.00001F);
        }
    }
}
