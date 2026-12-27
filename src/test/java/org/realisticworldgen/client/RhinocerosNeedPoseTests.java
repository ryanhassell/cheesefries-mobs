package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;
import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.realisticworldgen.fabric.fauna.RhinocerosPosture;
import org.realisticworldgen.fabric.fauna.WhiteRhinoceros.Work;

import static org.junit.jupiter.api.Assertions.*;

class RhinocerosNeedPoseTests {
    @Test void workBytesKeepExistingMeanings() {
        for(Work w:Work.values()) {
            assertSame(w,Work.decode(w.code()));
            if(w!=Work.DRINK)assertEquals(w.ordinal(),w.code());
        }
        assertTrue(Work.DRINK.code()<0);
    }

    @Test void lateTrackingReversalsAndMultipleRenderPasses() {
        var p=new RhinocerosPosture();
        p.tick(Work.SLEEP);
        assertEquals(1,p.rest(0));
        for(int i=0;i<3;i++)p.tick(Work.WALK);
        float last=p.rest(1);
        assertTrue(last>0&&last<1);
        p.tick(Work.SLEEP);
        assertEquals(last,p.rest(0));
        assertTrue(p.rest(.3F)>last);
        assertEquals(Work.WALK,p.stride());
        var s=new RhinocerosRenderState();
        s.work=Work.SLEEP;
        s.sample(p,.3F);
        float a=s.rest;
        s.sample(p,.99F);
        s.sample(p,.3F);
        assertEquals(a,s.rest);
        assertEquals(Work.WALK,s.stride);
        for(int i=0;i<12;i++)p.tick(Work.SLEEP);
        assertNull(p.stride());
        for(int i=0;i<8;i++)p.tick(Work.TELL);
        assertEquals(0,p.rest(1));
        for(int i=0;i<8;i++)p.tick(Work.DRINK);
        assertEquals(1,p.drink(1));
        for(int i=0;i<8;i++) {
            p.tick(Work.GRAZE);
            assertEquals(1,p.graze(.25F)+p.drink(.25F));
        }
        assertEquals(1,p.graze(1));
        for(int i=0;i<8;i++)p.tick(Work.IDLE);
        assertEquals(0,p.graze(1));
        s.sample(null,0);
        assertEquals(-1,s.rest);
        assertEquals(-1,s.drink);
        assertEquals(-1,s.graze);
    }

    @Test void foldedRearFeetAndLoweredMuzzleStayAboveTheGroundForBothLayers() {
        for(boolean calf:new boolean[]{false,true}) {
            var root=(calf?RhinocerosModel.createCalfLayer():RhinocerosModel.createBodyLayer()).bakeRoot();
            var model=new RhinocerosModel(root,calf);
            var p=new RhinocerosPosture();
            var s=new RhinocerosRenderState();
            s.isBaby=calf;
            var v=new Vector3f();
            float[] last={0,0};
            float bite=100,sip=100;
            for(int t=0;t<264;t++) {
                s.work=t<2?Work.IDLE:t<102?Work.GRAZE:t<162?Work.DRINK:t<195?Work.SLEEP:
                        t<198?Work.GRAZE:t<200?Work.SLEEP:t<202?Work.DRINK:t<241?Work.SLEEP:Work.IDLE;
                p.tick(s.work);
                for(int j=0;j<=3;j++) {
                    float part=j/3F;
                    s.ageInTicks=t+part;
                    s.sample(p,part);
                    model.setupAnim(s);
                    float[] y={-100,-100,-100,-100,100};
                    root.visit(new PoseStack(),(pose,path,index,cube)->{
                        float bottom=-100;
                        for(var f:cube.polygons)for(var corner:f.vertices()) {
                            pose.pose().transformPosition(corner.worldX(),corner.worldY(),corner.worldZ(),v);
                            bottom=Math.max(bottom,16*v.y);
                        }
                        if(path.endsWith(calf?"/head":"/muzzle"))y[0]=bottom;
                        if(path.endsWith("/body"))y[1]=bottom;
                        if(path.contains("/leg_")) {
                            y[2]=Math.max(y[2],bottom);
                            y[4]=Math.min(y[4],bottom);
                        }
                        y[3]=Math.max(y[3],bottom);
                    });
                    assertTrue(y[0]>0&&y[0]<=24.01F);
                    assertTrue(y[4]>=23.94F&&y[3]<24.06F);
                    if(s.rest+s.graze+s.drink>0) {
                        assertEquals(24,y[2],.004F);
                        assertEquals(24,y[4],.004F);
                    }
                    if(t>0&&j==0) {
                        assertEquals(last[0],y[0],.001F);
                        assertEquals(last[1],y[1],.001F);
                    }
                    last[0]=y[0];last[1]=y[1];
                    if(s.graze==1)bite=Math.min(bite,24-y[0]);
                    if(s.drink==1)sip=Math.min(sip,24-y[0]);
                }
            }
            assertTrue(bite<.2F&&sip<.2F);
        }
    }
}
