package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Ostrich.Work;

import static org.junit.jupiter.api.Assertions.*;

class OstrichContactTests {
    @Test void adultRest() {
        check(false,Work.SLEEP,OstrichModel.SLEEP_TICKS);
        check(false,Work.SIT_NEST,OstrichModel.SIT_TICKS);
        check(false,Work.DUST_ROLL,OstrichModel.DUST_TICKS);
    }

    @Test void chickRest() {check(true,Work.SLEEP,OstrichModel.CHICK_SLEEP_TICKS);}
    @Test void stationaryFeetStayPlanted() {
        check(false,Work.IDLE,OstrichModel.IDLE_TICKS);
        check(true,Work.IDLE,OstrichModel.CHICK_IDLE_TICKS);
    }
    @Test void adultFeeding() {check(false,Work.PECK,OstrichModel.PECK_TICKS);}
    @Test void chickFeeding() {check(true,Work.PECK,OstrichModel.CHICK_PECK_TICKS);}

    private static void check(boolean chick,Work work,float ticks) {
        var root=(chick?OstrichModel.createChickLayer():OstrichModel.createBodyLayer()).bakeRoot();
        var model=new OstrichModel(root,chick);
        var s=new OstrichRenderState();
        s.work=work;
        s.isBaby=chick;
        s.individual=0;
        var point=new Vector3f();
        float[] bill={Float.POSITIVE_INFINITY};
        for(int i=0;i<=100;i++) {
            s.ageInTicks=ticks*i/100F;
            model.setupAnim(s);
            root.visit(new PoseStack(),(pose,path,index,cube)->{
                float clearance=Float.POSITIVE_INFINITY;
                for(var face:cube.polygons) for(var v:face.vertices()) {
                    pose.pose().transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                    clearance=Math.min(clearance,24-16*point.y);
                }
                String frame=work+" "+path+" at "+s.ageInTicks;
                assertTrue(clearance>=-.002F,frame+" below ground by "+(-clearance));
                if(work==Work.PECK||work==Work.IDLE) {
                    if(path.contains("/foot_")) assertEquals(0,clearance,.002F,frame);
                    if(path.endsWith("/bill")) bill[0]=Math.min(bill[0],clearance);
                } else if(path.equals("/r/body")) assertEquals(0,clearance,.01F,frame);
            });
        }
        if(work==Work.PECK) assertEquals(0,bill[0],.15F,"Bill should reach the ground");
    }
}
