package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Tiger.Motion;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.fauna.Tiger.Motion.*;

class TigerWaterlineTests {
    private static final class Cat {
        final TigerRenderer.Model model;
        final TigerRenderer.State state=new TigerRenderer.State();
        final TigerRenderer.Waterline line=new TigerRenderer.Waterline();

        Cat(boolean cub) {
            model=new TigerRenderer.Model((cub?TigerRenderer.aYoung():TigerRenderer.a()).bakeRoot(),cub);
            state.isBaby=cub;
            state.walkAnimationSpeed=.22F;
        }

        List<Vector3f> frame(Motion action,int started,int tick,float partial,boolean wet,boolean ground) {
            state.ageInTicks=tick+partial;
            state.grounded=ground;
            line.sample(state,action,wet,started,tick,partial);
            model.setupAnim(state);
            var result=new ArrayList<Vector3f>();
            model.root().visit(new PoseStack(),(matrix,path,i,cube)->{
                for(var face:cube.polygons)for(var v:face.vertices()) {
                    var point=matrix.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f()).mul(16);
                    assertTrue(point.isFinite());
                    if(ground)assertTrue(point.y<=24.001F);
                    result.add(point);
                }
            });
            return result;
        }
    }

    private static void same(List<Vector3f> a,List<Vector3f> b) {
        assertEquals(a.size(),b.size());
        for(int i=0;i<a.size();i++)assertEquals(0,a.get(i).distance(b.get(i)),.0001);
    }

    @Test void firstAndLateSplashKeepTheOutgoingReleaseAndTheStrokeSurvivesHuntStop() {
        for(int elapsed:new int[]{1,8,9,10}) {
            var a=new Cat(false);
            int t=100+elapsed;
            same(a.frame(POUNCE,100,t-1,1,false,false),a.frame(POUNCE,100,t,0,true,false));
            same(a.frame(POUNCE,100,t,1,true,false),a.frame(IDLE,t+1,t+1,0,true,false));
            for(int i=1;i<=4;i++)a.frame(IDLE,t+1,t+i,1,true,false);
            same(new Cat(false).frame(IDLE,100,t+5,.5F,true,false),a.frame(IDLE,t+1,t+5,.5F,true,false));
        }
    }

    @Test void walkingAndSwimmingJoinInEitherDirectionEvenWhenContactReverses() {
        for(boolean cub:new boolean[]{false,true}) {
            var a=new Cat(cub);
            var last=a.frame(IDLE,0,6,1,false,true);
            for(int tick=7;tick<=22;tick++) {
                boolean water=tick<17&&(tick%2==1||tick>=12);
                same(last,a.frame(IDLE,0,tick,0,water,true));
                var middle=a.frame(IDLE,0,tick,.5F,water,true);
                last=a.frame(IDLE,0,tick,1,water,true);
                same(middle,a.frame(IDLE,0,tick,.5F,water,true));
            }
            same(new Cat(cub).frame(IDLE,0,22,1,false,true),last);
        }
    }

    @Test void freshTrackingAndAnOffscreenGapBypassOldWaterPoses() {
        var a=new Cat(false);
        a.frame(IDLE,0,40,1,true,false);
        same(new Cat(false).frame(POUNCE,75,76,.5F,false,false),a.frame(POUNCE,75,76,.5F,false,false));
        assertEquals("pounce",a.state.action);
    }
}
