package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.SnowshoeHare.State;
import org.realisticworldgen.planet.season.SeasonCoat;

import static org.junit.jupiter.api.Assertions.*;

class SnowshoeHareThumpTests {
    @Test void bothAgesPlantTheRightFootAndStrikeTwiceWithTheLeft() {
        var poses=new PoseStack();
        for(boolean baby:new boolean[]{false,true}) {
            var root=(baby?SnowshoeHareModel.createLeveretLayer():SnowshoeHareModel.createBodyLayer()).bakeRoot();
            var model=new SnowshoeHareModel(root,baby);
            var s=new SnowshoeHareRenderState();
            float last=0;
            int lifts=0;
            for(int i=0;i<=64;i++) {
                float t=i/8F;
                s.ageInTicks=151.625F+t;
                SnowshoeHareRenderer.fill(s,State.THUMP,SeasonCoat.Coat.WINTER,0,.25F,baby,State.IDLE,t/8,t);
                model.setupAnim(s);
                float[] soles={0,0};
                root.visit(poses,(pose,path,index,cube)->{
                    for(var side:cube.polygons) for(var v:side.vertices()) {
                        var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ())).mul(16);
                        assertTrue(p.y<=24.001F,path);
                        if(path.endsWith("/foot_l")) soles[0]=Math.max(soles[0],p.y);
                        if(path.endsWith("/foot_r")) soles[1]=Math.max(soles[1],p.y);
                    }
                });
                assertEquals(24,soles[1],.001);
                if(t==0||t>=3&&t<=4||t>=7) assertEquals(24,soles[0],.001);
                if(t==1.5F||t==5.5F) assertTrue(soles[0]<23.7F);
                float lift=-model.part("foot_l").xRot;
                if(lift>.5F&&last<=.5F) lifts++;
                assertTrue(Math.abs(lift-last)<.19F);
                last=lift;
            }
            assertEquals(2,lifts);
        }
    }

    @Test void lateArrivalAndInterruptedBlendNeverReplayTheFirstTap() {
        var model=new SnowshoeHareModel(SnowshoeHareModel.createBodyLayer().bakeRoot(),false);
        var s=new SnowshoeHareRenderState();
        SnowshoeHareRenderer.fill(s,State.THUMP,SeasonCoat.Coat.SUMMER,0,.8F,false,State.IDLE,0,5.5F);
        model.setupAnim(s);
        assertEquals(-.9F,model.part("foot_l").xRot,.001);
        for(State next:new State[]{State.WATCH,State.FREEZE,State.BOLT}) {
            for(int tick=0;tick<8;tick++) {
                SnowshoeHareRenderer.fill(s,next,SeasonCoat.Coat.SUMMER,0,.8F,false,State.THUMP,0,tick);
                model.setupAnim(s);
                assertEquals(0,model.part("foot_l").xRot,.001);
            }
        }
    }
}
