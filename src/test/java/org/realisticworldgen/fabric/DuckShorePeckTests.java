package org.realisticworldgen.fabric;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.DuckModel;
import org.realisticworldgen.client.DuckRenderState;
import org.realisticworldgen.fabric.fauna.VanillaHabitats;
import org.realisticworldgen.fabric.mob.GroundForage;

import static org.junit.jupiter.api.Assertions.*;
import static org.realisticworldgen.fabric.Duck.Work.*;

class DuckShorePeckTests {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void approachThenTwoPecksAndOneMeal() {
        var forage=new GroundForage<String>(GroundForage.DUCK_PECKS);
        forage.begin("worm");
        assertEquals(GroundForage.Act.WALK,forage.tick(0,9,false,()->fail("out of reach")));
        assertFalse(Duck.tips(FORAGE,(byte)0));
        float peck=0;
        int contacts=0;
        for(int t=1;t<=28;t++) {
            var act=forage.tick(t,.6,false,()->true);
            assertEquals(t==28?GroundForage.Act.TAKE:GroundForage.Act.PECK,act);
            byte phase=Duck.foragePhase(forage.peckPhase(),true,false);
            assertFalse(Duck.tips(FORAGE,phase));
            float next=Duck.shorePeck(peck,t==28?LOAF:FORAGE,phase);
            assertTrue(Math.abs(next-peck)<=.241F);
            if(next>.99F) contacts++;
            peck=next;
        }
        assertEquals(2,contacts);
        assertEquals(0,peck,.001);
        assertEquals(1,forage.taken());
        assertFalse(forage.mayLook(227,false));
        assertTrue(forage.mayLook(228,false));
    }

    @Test void movingPreyAndAlarmInterruptThePeck() {
        var forage=new GroundForage<String>(GroundForage.DUCK_PECKS);
        forage.begin("worm");
        float peck=0;
        for(int i=0;i<7;i++) {
            assertEquals(GroundForage.Act.PECK,forage.tick(i,.7,false,()->true));
            peck=Duck.shorePeck(peck,FORAGE,Duck.foragePhase(forage.peckPhase(),true,false));
        }
        assertEquals(1,peck,.001);
        assertEquals(GroundForage.Act.WALK,forage.tick(7,3,false,()->true));
        assertEquals(0,Duck.foragePhase(forage.peckPhase(),true,false));
        assertEquals(GroundForage.Act.ABORT,forage.tick(8,.6,true,()->true));
        assertEquals(0,forage.taken());
        for(var work:new Duck.Work[]{FLY,PADDLE,LOAF,NEST}) {
            float recovery=peck;
            for(int i=0;i<5;i++) recovery=Duck.shorePeck(recovery,work,(byte)-50);
            assertEquals(0,recovery,.001);
        }
    }

    @Test void swimmingKeepsTheWaterDipAndNeverUsesALandPeck() {
        for(int i=0;i<=100;i++) {
            assertTrue(Duck.tips(DABBLE,(byte)i));
            for(boolean grounded:new boolean[]{true,false}) {
                byte phase=Duck.foragePhase(i*.01F,grounded,true);
                assertEquals(Math.max(1,i),phase);
                assertEquals(i<50,Duck.tips(FORAGE,phase));
                assertEquals(0,Duck.shorePeck(0,FORAGE,phase));
            }
            assertEquals(0,Duck.foragePhase(i*.01F,false,false));
        }
    }

    @Test void vanillaGrassBanksSupportBothSpecies() {
        for(String biome:new String[]{"plains","meadow"}) {
            assertTrue(VanillaHabitats.accepts("duck",biome));
            assertTrue(VanillaHabitats.accepts("earthworm",biome));
        }
    }

    @Test void otherPosesOverrideResidualPecks() {
        var model=new DuckModel(DuckModel.createBodyLayer().bakeRoot());
        var body=model.root().getChild("body");
        var neck=body.getChild("neck0").getChild("neck1");
        var head=neck.getChild("head");
        for(int mode=0;mode<4;mode++) {
            var state=new DuckRenderState();
            switch(mode) {
                case 0->state.fly=1;
                case 1->state.brood=1;
                case 2->state.floating=1;
                case 3->state.tip=1;
            }
            model.setupAnim(state);
            float hull=body.xRot,reach=neck.xRot,pitch=head.xRot;
            state.peck=1;
            model.setupAnim(state);
            assertEquals(hull,body.xRot);
            assertEquals(reach,neck.xRot);
            assertEquals(pitch,head.xRot);
        }
    }

    @Test void shorePeckReachesTheBankWithBothFeetDown() {
        var model=new DuckModel(DuckModel.createBodyLayer().bakeRoot());
        var state=new DuckRenderState();
        float[] low={9,9,9,9},high={-9,-9,-9,-9};
        float[] stroke=new float[GroundForage.PECK_TICKS+1];
        for(int k=1;k<stroke.length;k++) {
            byte phase=Duck.foragePhase((k%GroundForage.PECK_TICKS)/(float)GroundForage.PECK_TICKS,true,false);
            stroke[k]=Duck.shorePeck(stroke[k-1],FORAGE,phase);
        }
        for(int actor=0;actor<16;actor++) {
            state.isBaby=(actor&1)==1;
            state.ageScale=state.isBaby?.5F:1;
            state.drake=(actor&2)==2;
            state.individual=actor/16F;
            state.yRot=actor%3==0?80:actor%3==1?-80:0;
            for(int i=0;i<=56;i++) {
                state.ageInTicks=actor*75+i*.25F;
                float t=i*.25F;
                int step=(int)t;
                float a=stroke[step],b=stroke[Math.min(step+1,GroundForage.PECK_TICKS)];
                state.peck=a+(b-a)*(t-step);
                model.setupAnim(state);
                float[] y={9,9,9,9};
                model.root().visit(new PoseStack(),(pose,path,index,cube)->{
                    int slot=path.contains("/foot_left")?0:path.contains("/foot_right")?1:
                            path.contains("/bill_")?2:path.endsWith("/head")?3:-1;
                    if(slot<0) return;
                    for(var face:cube.polygons)for(var v:face.vertices()) {
                        var p=pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),new Vector3f());
                        y[slot]=Math.min(y[slot],(1.5F-p.y)*state.ageScale);
                    }
                });
                for(int slot=0;slot<4;slot++) {
                    low[slot]=Math.min(low[slot],y[slot]);
                    if(slot!=2||i==28) high[slot]=Math.max(high[slot],y[slot]);
                }
            }
        }
        assertTrue(low[0]>-.003&&high[0]<.003&&low[1]>-.003&&high[1]<.003,"planted feet");
        assertTrue(low[2]>=0&&high[2]<.035&&low[3]>.06,"only the bill reaches the bank");
    }
}
