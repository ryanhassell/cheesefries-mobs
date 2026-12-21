package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Newt;

import static org.junit.jupiter.api.Assertions.*;

class NewtBiteTests {
    @Test void frontOfJawMeetsSoilAtSnapThenLifts() {
        var root=NewtModel.createBodyLayer().bakeRoot();
        var model=new NewtModel(root);
        var head=root.getChild("body").getChild("head");
        var jaw=head.getChild("jaw");
        var s=new NewtRenderState();
        var v=new Vector3f();
        s.eft=true;
        for(int phase=0;phase<24;phase++) for(int i=0;i<=4*Newt.BITE_TICKS;i++) {
            s.biteTicks=i*.25F;
            s.ageInTicks=phase*5+s.biteTicks;
            s.individual=phase*.23F;
            model.setupAnim(s);
            float[] floor={-100,-100,-100};
            root.visit(new PoseStack(),(p,path,index,cube)->{
                if(!path.equals("/body/head/jaw")&&!path.startsWith("/body/leg"))return;
                int part=path.endsWith("jaw")?0:1;
                for(var face:cube.polygons) for(var a:face.vertices()) {
                    p.pose().transformPosition(a.worldX(),a.worldY(),a.worldZ(),v);
                    floor[part]=Math.max(floor[part],16*v.y);
                    if(part==0&&a.worldZ()< -1.9F/16)floor[2]=Math.max(floor[2],16*v.y);
                }
            });
            assertTrue(floor[0]<=24.02F,"jaw under soil at "+s.biteTicks+" y="+floor[0]);
            if(i>=12&&i<=60)assertEquals(24F,floor[1],.02F);
            if(i==18)assertTrue(jaw.xRot>.40F);
            if(i==4*Newt.SNAP_TICK){
                assertEquals(0,jaw.xRot,.001F);
                assertEquals(24F,floor[2],.05F);
            }
            if(i==46)assertTrue(head.xRot<-.45F&&floor[2]>22&&floor[2]<23,"raised tip y="+floor[2]);
        }
    }

    @Test void ordinaryGaitAndAdultRiseIgnoreStaleBiteTime() {
        var root=NewtModel.createBodyLayer().bakeRoot();
        var model=new NewtModel(root);
        var head=root.getChild("body").getChild("head");
        var s=new NewtRenderState();
        for(boolean rising:new boolean[]{false,true}) {
            s.rising=rising;
            s.rise=.7F;
            s.biteTicks=-1;
            model.setupAnim(s);
            float jaw=head.getChild("jaw").xRot,pitch=head.xRot;
            s.biteTicks=Newt.SNAP_TICK;
            model.setupAnim(s);
            assertEquals(jaw,head.getChild("jaw").xRot);
            assertEquals(pitch,head.xRot);
            NewtRenderer.fill(s,0,0,0,0,0,true,0);
            assertEquals(-1,s.biteTicks);
            s.eft=false;
        }
    }
}
