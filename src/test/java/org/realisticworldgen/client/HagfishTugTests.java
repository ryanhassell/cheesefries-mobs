package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Hagfish;
import org.realisticworldgen.fabric.fauna.Hagfish.Pose;
import org.realisticworldgen.fabric.mob.GatherGoal;

import static org.junit.jupiter.api.Assertions.*;

class HagfishTugTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }
    private final ModelPart root=HagfishModel.createBodyLayer().bakeRoot();
    private final HagfishModel model=new HagfishModel(root);
    private final HagfishRenderState st=new HagfishRenderState();

    private void feed(float phase) {
        st.pose=st.prior=Pose.FEED;
        st.isInWater=true;
        st.knot=.7F;
        st.bite=phase;
        model.setupAnim(st);
    }

    private Vector3f point(float x,float y,float z,String... path) {
        var stack=new PoseStack();
        ModelPart part=root;
        for(String name:path) {
            part=part.getChild(name);
            part.translateAndRotate(stack);
        }
        return stack.last().pose().transformPosition(x/16,y/16,z/16,new Vector3f()).mul(16);
    }
    private Vector3f lip() {return point(0,.5F,-2,"seg0","head");}

    private static float finClearance(ModelPart link,int firstChild) {
        var stack=new PoseStack();
        for(int j=firstChild;j<HagfishModel.LINKS.length;j++) {
            link=link.getChild(HagfishModel.LINKS[j]);
            link.translateAndRotate(stack);
        }
        var local=new Vector3f();
        float gap=Float.POSITIVE_INFINITY;
        for(int y=-15;y<=15;y++) for(int z=0;z<=20;z++) {
            stack.last().pose().transformPosition(0,y/160F,z/160F,local).mul(16);
            float d=Math.max(Math.max(Math.abs(local.x),Math.abs(local.y)),Math.abs(local.z-.5F))-.5F;
            gap=Math.min(gap,d);
        }
        return gap;
    }
    @Test void thePaddleClearsBothFrontLinksAcrossTheTug() {
        float near0=1,near1=1;
        var body=root.getChild("seg0");
        for(int i=0;i<20;i++) for(int j=0;j<=40;j++) {
            st.individual=i/20F;
            st.ageInTicks=35*i+.5F*j;
            st.wave=.2F*j;
            feed(.49F+.012F*j);
            near0=Math.min(near0,finClearance(body,1));
            near1=Math.min(near1,finClearance(body.getChild("seg1"),2));
        }
        assertTrue(near0>.075F);
        assertTrue(near1>.075F);
    }

    @Test void theKnotStaysPlantedWhileTheFirstTwoLinksDrawTheMouthBack() {
        for(int i=0;i<16;i++) {
            st.individual=i/16F;
            st.wave=i*.935F;
            st.ageInTicks=i*17;
            feed(.5F);
            var start=lip();
            var brace=point(0,0,0,"seg0","seg1","seg2");
            var tip=point(0,0,2,"seg0","seg1","seg2","seg3","seg4","fin_fold");
            feed(.7F);
            var pulled=lip();
            assertTrue(pulled.z-start.z>.48F&&pulled.z-start.z<.6F);
            assertTrue(Math.abs(pulled.x-start.x)<.12F);
            assertEquals(0,brace.distance(point(0,0,0,"seg0","seg1","seg2")),.002F);
            assertEquals(0,tip.distance(point(0,0,2,"seg0","seg1","seg2","seg3","seg4","fin_fold")),.002F);
            feed(.7F);
            assertEquals(0,pulled.distance(lip()),.001F);
            feed(.95F);
            assertTrue(start.distance(lip())<.1F);
        }
    }

    @Test void theMouthStaysNearTheFoodAndNoPartPassesThroughTheBed() {
        for(int i=0;i<16;i++) for(int j=0;j<GatherGoal.BITE;j++) {
            st.individual=i/16F;
            st.ageInTicks=i*17+2*j;
            st.wave=st.ageInTicks*.08F;
            feed(j/(float)GatherGoal.BITE);
            float gap=HagfishModel.FLOOR-lip().y;
            assertTrue(gap>=0&&gap<.3F);
            root.visit(new PoseStack(),(pose,path,index,cube)->{
                for(var face:cube.polygons) for(var v:face.vertices()) {
                    float y=pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f()).y*16;
                    assertTrue(y<=HagfishModel.FLOOR,()->path+" entered the bed at "+y);
                }
            });
        }
    }

    @Test void theToothPlateStaysAttachedWhileRakingPastTheSnout() {
        var tooth=root.getChild("seg0").getChild("head").getChild("tooth_plate");
        for(int t=0;t<60;t++) {
            feed(t/60F);
            var stack=new PoseStack();
            tooth.translateAndRotate(stack);
            var rear=stack.last().pose().transformPosition(0,0,.5F/16,new Vector3f()).mul(16);
            assertTrue(rear.y<.5F&&rear.z>=-2F&&rear.z<0F);
            if(t==30) {
                var front=stack.last().pose().transformPosition(0,0,-.5F/16,new Vector3f()).mul(16);
                assertTrue(front.z<-2.8F);
            }
        }
    }

    @Test void noTugBeforeGripOnAnUnformedKnotOrAtTheEndOfTheBite() {
        for(int tick=0;tick<GatherGoal.BITE;tick++) {
            feed(1-(GatherGoal.BITE-tick)/(float)GatherGoal.BITE);
            var f=HagfishModel.blended(st);
            if(st.bite<=.5F||st.bite>=.94F) assertEquals(0,f.pull);
            if(tick==42) assertEquals(1,f.pull,.001F);
            st.knot=.2F;
            assertEquals(0,HagfishModel.blended(st).pull);
        }
    }

    @Test void interruptionsCannotReplayThePullWhileBlendingOutOfFeed() {
        feed(.7F);
        assertEquals(1,HagfishModel.blended(st).pull,.001F);
        st.blend=.2F;
        for(var pose:Pose.values()) if(pose!=Pose.FEED) {
            st.pose=pose;
            var mixed=HagfishModel.blended(st);
            assertEquals(0,mixed.pull);
            assertEquals(0,mixed.plate);
            model.setupAnim(st);
            assertEquals(-2F,root.getChild("seg0").z);
        }
        assertEquals(Pose.SLIME,Hagfish.poseOf(true,1,false,false,true,false));
        assertEquals(Pose.KNOT,Hagfish.poseOf(true,15,false,false,true,false));
        assertEquals(Pose.FLOP,Hagfish.poseOf(false,1,false,false,true,false));
    }

    @Test void packetsEaseForwardButResetsAndLateObserversSkipTheMissedMotion() {
        var seen=HagfishRenderer.Seen.update(null,Pose.FEED,50,.5F);
        float delta=1F/GatherGoal.BITE;
        seen=HagfishRenderer.Seen.update(seen,Pose.FEED,52,.5F+delta);
        assertEquals(.5F,seen.sample(52));
        assertEquals(.5F+delta*.5F,seen.sample(53),.00001F);
        assertEquals(.5F+delta,seen.sample(54));
        seen=HagfishRenderer.Seen.update(seen,Pose.FEED,88,.85F);
        assertEquals(.85F,seen.sample(88));
        seen=HagfishRenderer.Seen.update(seen,Pose.FEED,89,0);
        assertEquals(0,seen.sample(89));
        seen=HagfishRenderer.Seen.update(seen,Pose.SLIME,90,.75F);
        assertEquals(0,seen.sample(90));
    }

    @Test void theBriefGapBetweenBitesDoesNotSnapTheKnotStraight() {
        for(var gap:new Pose[]{Pose.LIE,Pose.SWIM}) {
            feed(0);
            var seen=HagfishRenderer.Seen.update(null,Pose.FEED,90,.95F);
            seen=HagfishRenderer.Seen.update(seen,gap,100,0);
            st.pose=seen.pose();st.prior=seen.prior();
            st.blend=HagfishRenderer.blendOf(102-seen.since());
            model.setupAnim(st);
            var before=point(0,0,1,"seg0","seg1","seg2","seg3");
            seen=HagfishRenderer.Seen.update(seen,Pose.FEED,102,0);
            st.pose=seen.pose();st.prior=seen.prior();
            st.blend=HagfishRenderer.blendOf(102-seen.since());
            model.setupAnim(st);
            assertEquals(0,before.distance(point(0,0,1,"seg0","seg1","seg2","seg3")),.001F);
            assertEquals(1,HagfishRenderer.blendOf(104-seen.since()));
        }
    }

    @Test void aFullGatherCycleDrawsBackOnceAfterContactWithTheNormalSwimWave() {
        for(int i=0;i<12;i++) {
            st.individual=i/12F;
            st.isInWater=true;
            HagfishRenderer.Seen seen=null;
            Vector3f grip=null;
            int tugs=0;
            float prior=0;
            float pullBack=0;
            for(int frame=0;frame<GatherGoal.BITE*4;frame++) {
                float now=frame*.5F;
                int remaining=GatherGoal.BITE-frame/4;
                float phase=1-remaining/(float)GatherGoal.BITE;
                var pose=Hagfish.poseOf(true,100,false,false,phase>0,false);
                seen=HagfishRenderer.Seen.update(seen,pose,now,phase);
                st.pose=seen.pose();st.prior=seen.prior();
                st.bite=seen.sample(now);
                st.ageInTicks=now;
                st.knot=Math.clamp((now-2)*.05F,0F,.7F);
                st.wave=now*.08F;
                st.blend=HagfishRenderer.blendOf(now-seen.since());
                model.setupAnim(st);
                float strength=HagfishModel.blended(st).pull;
                if(strength>0&&prior==0) tugs++;
                assertTrue(Math.abs(strength-prior)<.04F);
                prior=strength;
                if(st.bite<=.5F) grip=lip();
                if(strength>.99F) pullBack=Math.max(pullBack,lip().z-grip.z);
            }
            assertEquals(1,tugs);
            assertTrue(pullBack>.38F,"retreat "+pullBack);
            assertEquals(0,prior);
        }
    }

    @Test void bothPackagesOfferAnUnderwaterFoodTrigger() {
        assertTrue(org.realisticworldgen.fabric.fauna.VanillaHabitats.accepts("hagfish","deep_ocean"));
        assertTrue(org.realisticworldgen.fabric.fauna.MoreFaunaRows.ROWS.stream().anyMatch(s->s.id.equals("hagfish")));
        assertTrue(org.realisticworldgen.fabric.mob.CarcassGoal.dropWanted(true,true,true));
        assertFalse(org.realisticworldgen.fabric.mob.CarcassGoal.dropWanted(true,true,false));
        assertEquals(Pose.FEED,Hagfish.poseOf(true,100,false,false,true,false));
    }
}
