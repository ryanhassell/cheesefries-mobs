package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Giraffe;
import org.realisticworldgen.fabric.fauna.GiraffeBrowseLessonGoal;

import static org.junit.jupiter.api.Assertions.*;

class GiraffeBrowseLessonPoseTests {
    private static final class Rig {
        final ModelPart root=GiraffeModel.createBodyLayer().bakeRoot();
        final GiraffeRenderState state=new GiraffeRenderState();
        final GiraffeModel model;
        final Vector3f lip=new Vector3f(),center=new Vector3f();
        float high,sole,side;
        int feet;
        Rig(boolean calf,boolean bull) {
            model=new GiraffeModel(root,calf);
            state.work=calf?Giraffe.Work.IDLE:Giraffe.Work.BROWSE_HIGH;
            state.isBaby=calf;
            state.stoop=!calf;
            state.scale=bull?(float)Giraffe.BULL_SCALE:1;
        }
        void pose(float time) {pose(time,true);}
        void pose(float time,boolean enabled) {
            state.lesson=enabled?time:-1;
            state.ageInTicks=200+time;
            model.setupAnim(state);
            high=side=feet=0;
            sole=10;
            root.visit(new PoseStack(),(pose,path,index,cube)->{
                if(path.endsWith("/head")&&index==1) {
                    pose.pose().transformPosition(0,-2/16f,-7/16f,lip);
                    pose.pose().transformPosition(0,0,-7/16f,center);
                    for(var v:new Vector3f[]{lip,center}) {
                        v.y=1.5f-v.y;
                        v.z=-v.z;
                        v.mul(state.scale);
                    }
                }
                float low=10;
                for(var face:cube.polygons) for(var vertex:face.vertices()) {
                    var p=pose.pose().transformPosition(vertex.worldX(),vertex.worldY(),vertex.worldZ(),new Vector3f());
                    float height=(1.5F-p.y)*state.scale;
                    high=Math.max(high,height);
                    low=Math.min(low,height);
                    side=Math.max(side,Math.abs(p.x)*state.scale);
                }
                sole=Math.min(sole,low);
                if(path.contains("/leg_")) {
                    feet++;
                    assertEquals(0,low,.001);
                }
            });
            assertEquals(4,feet);
            assertTrue(sole>-.001);
        }
    }

    @Test void adultNipsTheCrownWithTheLipsAndLeavesHornsClear() {
        for(boolean bull:new boolean[]{false,true}) {
            var rig=new Rig(false,bull);
            var prev=new Vector3f();
            for(int i=0;i<=GiraffeBrowseLessonGoal.DURATION*2;i++) {
                rig.pose(i*.5F);
                assertTrue(rig.high<4,"canopy clearance at "+i+" = "+rig.high);
                assertTrue(rig.side<.65);
                if(i>0) assertTrue(prev.distance(rig.lip)<.03);
                prev.set(rig.lip);
            }
            float settled=rig.lip.y;
            rig.pose(GiraffeBrowseLessonGoal.PLUCK);
            assertEquals(3.98,rig.lip.y,.014);
            assertEquals(bull?2.554:2.114,rig.lip.z,.002);
            assertTrue(rig.lip.y>settled+.02);
            assertEquals(rig.high,rig.lip.y,.001);
        }
    }

    @Test void calfStretchesLateCatchesChewsAndSettlesOnAllFourFeet() {
        var rig=new Rig(true,false);
        var prev=new Vector3f();
        for(int i=0;i<=GiraffeBrowseLessonGoal.DURATION*2;i++) {
            rig.pose(i*.5F);
            assertTrue(rig.high<1.89);
            assertTrue(rig.side<.35);
            if(i>0) assertTrue(prev.distance(rig.center)<.04);
            prev.set(rig.center);
        }
        rig.pose(0);
        float idle=rig.center.y;
        rig.pose(GiraffeBrowseLessonGoal.PLUCK);
        float watching=rig.center.y;
        rig.pose(GiraffeBrowseLessonGoal.CATCH);
        assertEquals(.61,rig.center.z,.007);
        assertEquals(1.77,rig.center.y,.007);
        assertTrue(idle+.1<watching&&watching+.05<rig.center.y);
        rig.pose(GiraffeBrowseLessonGoal.CATCH+5);
        assertTrue(rig.center.y<1.74);
        rig.pose(GiraffeBrowseLessonGoal.DURATION);
        var end=new Vector3f(rig.center);
        rig.pose(GiraffeBrowseLessonGoal.DURATION,false);
        assertEquals(0,rig.center.distance(end),.0001);
    }

    @Test void noPoseLeaksIntoDrinkEscapeOrSleep() {
        var calf=new Rig(true,false);
        var state=calf.state;
        for(var work:Giraffe.Work.values()) {
            if(work==Giraffe.Work.IDLE) continue;
            state.work=work;
            state.lesson=GiraffeBrowseLessonGoal.CATCH;
            assertEquals(0,state.lessonWeight());
        }
        state.work=Giraffe.Work.IDLE;
        state.stoop=true;
        assertEquals(0,state.lessonWeight());
        state.stoop=false;
        state.kick=2;
        assertEquals(0,state.lessonWeight());
        state.kick=0;
        state.lesson=-1;
        assertEquals(0,state.lessonWeight());
    }
}
