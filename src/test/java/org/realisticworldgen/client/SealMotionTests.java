package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.GreySealRenderState.Pose;
import org.realisticworldgen.fabric.fauna.GreySeal;
import org.realisticworldgen.fabric.fauna.GreySeal.Work;

import javax.imageio.ImageIO;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

class SealMotionTests {
    private static GreySealModel model(boolean pup) {
        return new GreySealModel((pup?GreySealModel.createPupLayer():GreySealModel.createBodyLayer()).bakeRoot());
    }

    @Test void allTenClipsUseTheirAuthoredTimesExceptTheDistanceDrivenStride() {
        for(var pose:Pose.values()) {
            int length=switch(pose) {
                case IDLE->96;
                case GALUMPH,SWIM->24;
                case HAUL->72;
                case DIVE->32;
                case BOTTLE->80;
                case CATCH->GreySeal.CATCH_SHOWN;
                case FLEE->18;
                case SLEEP->84;
                case NURSE->48;
            };
            assertEquals(length,SealClips.length(pose),pose.name());
            if(pose==Pose.CATCH) continue;
            float walk=pose==Pose.GALUMPH?1.5F/.35F:0;
            assertEquals(.5F,GreySealModel.phaseFor(pose,.25F*length,.25F,walk),.00001F,pose.name());
            assertEquals(.5F,GreySealModel.phaseFor(pose,1.25F*length,.25F,walk),.00001F,pose.name());
        }
    }

    @Test void adultAndPupUseTheSameStrokeWithLocalOffsetsAndIndividualRestAngles() {
        for(boolean pup:new boolean[]{false,true}) {
            var model=model(pup);
            var torso=model.root().getChild("torso");
            var fore=torso.getChild("ff_l");
            var hind=torso.getChild("hind");
            var state=new GreySealRenderState();
            state.pose=Pose.GALUMPH;
            state.isBaby=pup;
            state.walkAnimationPos=BabyWalk.vanilla(10F/24/.35F,pup);
            model.setupAnim(state);
            float size=pup?.5F:1;
            assertEquals(-9*Mth.DEG_TO_RAD,torso.xRot,.00001F);
            assertEquals(-Mth.DEG_TO_RAD,torso.yRot,.00001F);
            assertEquals(torso.getInitialPose().y()-.97F*size,torso.y,.00001F);
            assertEquals(hind.getInitialPose().z()-.64F*size,hind.z,.00001F);
            assertEquals(fore.getInitialPose().y()+.96F*size,fore.y,.00001F);
            assertEquals(fore.getInitialPose().xRot()+6*Mth.DEG_TO_RAD,fore.xRot,.00001F);
            assertEquals(fore.getInitialPose().zRot()-7*Mth.DEG_TO_RAD,fore.zRot,.00001F);
            // Reuse the same model for an unrelated seal. No offsets should leak into the rest key.
            model.pose(Pose.IDLE,0,0,0,pup);
            for(var part:model.allParts()) assertEquals(part.getInitialPose(),part.storePose());
        }
    }

    @Test void catchStartsOnTheSyncedTickStrikesAtTenAndHoldsItsLastKey() {
        var clock=new GreySeal.RenderClock();
        var state=new GreySealRenderState();
        var model=model(false);
        var torso=model.root().getChild("torso");
        var head=torso.getChild("head");
        clock.tick(843,Work.DIVE,true,0);
        clock.tick(957,Work.CATCH,true,0);
        state.readClock(clock,957,.5F);
        assertEquals(Pose.DIVE,state.previous);
        assertEquals(.5F,state.poseAge);
        for(int t:new int[]{10,16,24,48}) {
            clock.tick(957+t,Work.CATCH,true,.5F);
            state.readClock(clock,957+t,0);
            state.ageInTicks=957+t;
            model.setupAnim(state);
            assertEquals(t,state.poseAge);
            assertEquals((t==10?8:t==16?-20:-2)*Mth.DEG_TO_RAD,head.xRot,.00001F);
            assertEquals(torso.getInitialPose().z()+(t<24?-1.04F:0),torso.z,.00001F);
        }
        clock.tick(1006,Work.SWIM,true,.5F);
        state.readClock(clock,1006,0);
        model.setupAnim(state);
        assertEquals(Pose.CATCH,state.previous);
        assertEquals(49,state.previousAge);
        assertEquals(-2*Mth.DEG_TO_RAD,head.xRot,.00001F);
        clock.tick(1100,Work.CATCH,true,0);
        state.readClock(clock,1100,0);
        assertEquals(0,state.poseAge);
    }

    @Test void thePupReachesUpAndStaysAtTheCowsSideThroughoutTheNuzzle() {
        var pup=model(true);
        var cow=model(false);
        var small=pup.root().getChild("torso").getChild("head");
        var large=cow.root().getChild("torso").getChild("head");
        var s=new GreySealRenderState();
        s.individual=0;
        s.pose=Pose.NURSE;
        var stack=new PoseStack();
        var point=new Vector3f();
        for(int t=0;t<96;t++) {
            s.ageInTicks=t*.5F;
            s.isBaby=true;
            pup.setupAnim(s);
            s.isBaby=false;
            cow.setupAnim(s);
            assertTrue(small.xRot<0&&large.xRot>0);
            assertTrue(Math.abs(small.xRot)<large.xRot);
            assertTrue(Math.abs(small.yRot)<Math.abs(large.yRot));
            assertEquals((large.z-large.getInitialPose().z())*.5F,small.z-small.getInitialPose().z(),.00001F);
            double[] span={0,0};
            cow.root().visit(stack,(pose,path,index,cube)->{
                if(!path.endsWith("/torso")) return;
                for(var face:cube.polygons) for(var v:face.vertices()) {
                    pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                    span[0]=Math.max(span[0],Math.abs(point.x)*GreySeal.COW_SCALE);
                }
            });
            pup.root().visit(stack,(pose,path,index,cube)->{
                if(!path.endsWith("/muzzle")) return;
                for(var face:cube.polygons) for(var v:face.vertices()) {
                    pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                    span[1]=Math.max(span[1],-point.z);
                }
            });
            assertEquals(.88,span[0]+span[1],.04,"tick "+s.ageInTicks);
        }
    }

    @Test void surfacingContinuesTheDiveFadeThroughTheBottleLiftAndSleepEasesBothWays() {
        var clock=new GreySeal.RenderClock();
        clock.tick(1,Work.DIVE,true,0);
        clock.tick(50,Work.SWIM,true,0);
        clock.tick(51,Work.BOTTLE,true,0);
        assertEquals(50,clock.since());
        assertEquals(Work.DIVE,clock.previous());
        checkFade(Pose.DIVE,Pose.SWIM,7);
        checkFade(Pose.SLEEP,Pose.HAUL,12);
        checkFade(Pose.HAUL,Pose.SLEEP,12);
    }

    @Test void crossingTheWaterlineBackwardsRetracesTheUnfinishedStrokeBlend() {
        for(boolean pup:new boolean[]{false,true}) {
            var model=model(pup);
            for(var start:new Work[]{Work.DIVE,Work.SWIM}) for(int delay=1;delay<=8;delay++) {
                Work away=start==Work.DIVE?Work.SWIM:Work.DIVE;
                var clock=new GreySeal.RenderClock();
                clock.tick(1,start,true,0);
                clock.tick(100,away,true,0);
                int t=100+delay;
                float[] boundary=stroke(model,pup,clock,t-1,1);
                clock.tick(t,start,true,0);
                assertArrayEquals(boundary,stroke(model,pup,clock,t,0),.00001F,"waterline jump");
                assertEquals(t,clock.since());
                assertEquals(100,clock.previousSince());
                var settled=new GreySeal.RenderClock();
                settled.tick(1,start,true,0);
                int end=t+Math.min(7,delay);
                assertArrayEquals(stroke(model,pup,settled,end,0),stroke(model,pup,clock,end,0),.00001F);
            }
        }
    }

    @Test void repeatedReversalsKeepProgressAndNeverAdvanceACatch() {
        var model=model(false);
        var clock=new GreySeal.RenderClock();
        clock.tick(1,Work.DIVE,true,0);
        for(int t=40;t<54;t++) {
            float[] before=stroke(model,false,clock,t-1,1);
            clock.tick(t,t%2==0?Work.BOTTLE:Work.DIVE,true,0);
            assertArrayEquals(before,stroke(model,false,clock,t,0),.00001F,"repeated jump");
        }
        clock.tick(54,Work.CATCH,true,0);
        var control=new GreySeal.RenderClock();
        control.tick(53,Work.DIVE,true,0);
        control.tick(54,Work.CATCH,true,0);
        for(int t=54;t<=58;t++)
            assertArrayEquals(stroke(model,false,control,t,.5F),stroke(model,false,clock,t,.5F),0F);
    }

    private static float[] stroke(GreySealModel model,boolean pup,GreySeal.RenderClock clock,int tick,float partial) {
        var state=new GreySealRenderState();
        state.isBaby=pup;
        state.isInWater=true;
        state.ageInTicks=tick+partial;
        state.readClock(clock,tick,partial);
        model.setupAnim(state);
        var parts=model.root().createPartLookup();
        float[] values=new float[SealClips.SIZE];
        for(int i=0;i<values.length;i+=6) {
            var part=parts.apply(SealClips.bone(i/6));
            values[i]=part.xRot;values[i+1]=part.yRot;values[i+2]=part.zRot;
            values[i+3]=part.x;values[i+4]=part.y;values[i+5]=part.z;
        }
        return values;
    }

    private static void checkFade(Pose from,Pose to,int duration) {
        var model=model(false);
        var head=model.root().getChild("torso").getChild("head");
        var s=new GreySealRenderState();
        s.pose=to;
        s.previous=from;
        s.individual=0;
        for(float u:new float[]{0,.25F,.5F,.75F,1}) {
            s.poseAge=u*duration;
            s.ageInTicks=8+s.poseAge;
            model.pose(from,s.ageInTicks/SealClips.length(from),0,0,false);
            float before=head.xRot;
            model.pose(to,s.ageInTicks/SealClips.length(to),0,0,false);
            float after=head.xRot;
            model.setupAnim(s);
            assertEquals(Mth.lerp(u*u*(3-2*u),before,after),head.xRot,.00001F);
        }
    }

    @Test void onlyDrySealsBlinkAndSleepKeepsEachCoatClosed() throws IOException {
        var s=new GreySealRenderState();
        for(boolean pup:new boolean[]{true,false}) for(boolean male:new boolean[]{true,false}) {
            String coat="grey_seal"+(pup?"_pup":male?"":"_cow");
            assertEquals(GreySealRenderer.textureFor(pup,male),GreySealRenderer.textureFor(pup,male,false));
            assertEquals("textures/entity/grey_seal/"+coat+"_sleep.png",GreySealRenderer.textureFor(pup,male,true).getPath());
            for(boolean closed:new boolean[]{false,true}) {
                var id=GreySealRenderer.textureFor(pup,male,closed);
                var resource=getClass().getResource("/assets/"+id.getNamespace()+"/"+id.getPath());
                assertNotNull(resource,id.toString());
                var image=ImageIO.read(resource);
                assertEquals(pup?32:64,image.getWidth());
                assertEquals(pup?32:64,image.getHeight());
            }
        }
        s.individual=0;
        s.pose=Pose.HAUL;
        int blink=0;
        for(int t=0;t<173;t++) {
            s.ageInTicks=t;
            if(s.eyesClosed()) blink++;
        }
        assertEquals(2,blink);
        s.ageInTicks=173;
        assertTrue(s.eyesClosed());
        s.individual=.37F;
        assertFalse(s.eyesClosed());
        s.pose=Pose.SLEEP;
        assertTrue(s.eyesClosed());
        s.pose=Pose.IDLE;
        s.individual=0;
        s.isInWater=true;
        assertFalse(s.eyesClosed());
    }
}
