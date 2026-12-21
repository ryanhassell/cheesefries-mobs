package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.mob.BirdBody;
import org.realisticworldgen.fabric.bird.BirdFlight.Phase;
import org.realisticworldgen.fabric.fauna.Condor.Work;
import org.realisticworldgen.fabric.fauna.PerchBird.Act;
import org.realisticworldgen.fabric.mob.MobBehaviour.Doing;

import static org.junit.jupiter.api.Assertions.*;

class CondorSunPoseTests {
    @Test void twoWingsOpenTogetherAndRefoldOnPlantedFeet() {
        var root=CondorModel.createBodyLayer().bakeRoot();
        var model=new CondorModel(root);
        var body=root.getChild("body");
        var r=BirdBody.feathers(body,1);
        var l=BirdBody.feathers(body,-1);
        var point=new Vector3f();
        var stack=new PoseStack();
        var state=new CondorRenderState();
        for(boolean ledge:new boolean[]{true,false}) {
            for(int i=0;i<=Act.STRETCH.ticks*2;i++) {
                CondorRenderer.fill(state,Work.IDLE,Phase.GROUNDED,0,0,ledge,Act.STRETCH,i/2,i%2*.5F,Doing.IDLE,0,0,.45F);
                state.ageInTicks=37+i*.5F;
                model.setupAnim(state);
                assertEquals(CondorModel.PERCH_PITCH,body.xRot,.001);
                assertEquals(-body.xRot,body.getChild("thigh_right").xRot,.001);
                assertEquals(-body.xRot,body.getChild("thigh_left").xRot,.001);
                if(i>=14&&i<=24) {
                    assertTrue(r.arm().zRot<-.3F&&l.arm().zRot>.3F);
                    assertEquals(-r.hand().yRot,l.hand().yRot,.001);
                    assertTrue(Math.abs(r.hand().yRot)<.2F);
                }
                if(i==0||i==Act.STRETCH.ticks*2)assertTrue(Math.abs(r.hand().yRot)>1.5F);
                root.visit(stack,(p,path,index,cube)->{
                    if(!path.contains("wing_"))return;
                    for(var face:cube.polygons)for(var v:face.vertices()) {
                        p.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                        assertTrue(point.isFinite()&&point.y<1.46F&&point.y>-.1F,()->path+" floor "+point.y);
                        assertTrue(point.x*point.x+point.z*point.z<1.75F*1.75F,()->path+" reach "+point);
                    }
                });
            }
        }
    }

    @Test void noStaleWingsWhenSomethingElseTakesOver() {
        var s=new CondorRenderState();
        for(int i=0;i<11;i++) {
            CondorRenderer.fill(s,Work.IDLE,Phase.GROUNDED,0,0,true,Act.STRETCH,10,0,Doing.IDLE,0,0,.6F);
            assertEquals(.5F,s.sun);
            s.isBaby=i==9;
            s.walkAnimationSpeed=i==10?.15F:0;
            CondorRenderer.fill(s,i==0?Work.HOP:i==1?Work.THERMAL:Work.IDLE,
                    i==2?Phase.CLIMB:i==3?Phase.CRUISE:i==4?Phase.DESCEND:Phase.GROUNDED,
                    i==5?.4F:0,i==6?.6F:0,true,i==7?Act.PREEN:Act.STRETCH,10,0,
                    i==8?Doing.SCAVENGE:Doing.IDLE,1,0,.6F);
            assertEquals(0F,s.sun);
            s.isBaby=false;
        }
    }
}
