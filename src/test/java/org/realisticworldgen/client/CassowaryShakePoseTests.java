package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.Cassowary;
import static org.junit.jupiter.api.Assertions.*;

class CassowaryShakePoseTests {
    @Test void shakeReversesAndFollowsThroughWithBothFeetPlanted() {
        for(boolean chick:new boolean[]{false,true}) {
            var rig=new CassowaryRenderer.Model((chick?CassowaryRenderer.Model.chick():CassowaryRenderer.Model.layer()).bakeRoot());
            var s=new CassowaryRenderer.State();
            var bounds=new float[]{0,0,0,0};
            float left=0,right=0,prev=0,lag=0;
            for(int i=0;i<=Cassowary.SHAKE_TICKS*4;i++) {
                s.ageInTicks=s.shake=i*.25F;
                rig.setupAnim(s);
                float turn=rig.neck.zRot;
                left=Math.min(left,turn);
                right=Math.max(right,turn);
                assertTrue(Math.abs(turn-prev)<.052F);
                prev=turn;
                if(!chick) {
                    lag=Math.max(lag,Math.abs(rig.rump.zRot));
                    assertEquals(.07F-1.5F*rig.rump.zRot,rig.wattle_r.zRot,.001F);
                }
                bounds[0]=bounds[1]=0;
                rig.body.visit(new PoseStack(),(pose,path,index,cube)->{
                    for(var face:cube.polygons)for(var v:face.vertices()) {
                        var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ())).mul(16);
                        assertTrue(p.y<=24.001F);
                        if(path.startsWith("/hip_r"))bounds[0]=Math.max(bounds[0],p.y);
                        if(path.startsWith("/hip_l"))bounds[1]=Math.max(bounds[1],p.y);
                        bounds[2]=Math.max(bounds[2],(float)Math.hypot(p.x,p.z));
                        bounds[3]=Math.max(bounds[3],24-p.y);
                    }
                });
                assertEquals(24,bounds[0],.001F);
                assertEquals(24,bounds[1],.001F);
            }
            assertTrue(left<-.14F&&right>.14F);
            assertEquals(0,prev,.001F);
            if(!chick)assertTrue(lag>.13F);
            assertTrue(bounds[2]<16*(chick?.76:1.2),"sweep "+bounds[2]);
            assertTrue(bounds[3]<32,"height "+bounds[3]);
            if(chick)assertTrue(bounds[3]>16,"chicks need a second block of headroom");
        }
    }

    @Test void defenseAndRunningOverrideEvenALateShakePacket() {
        var rig=new CassowaryRenderer.Model(CassowaryRenderer.Model.layer().bakeRoot());
        var s=new CassowaryRenderer.State();
        s.shake=5;
        rig.setupAnim(s);
        assertTrue(Math.abs(rig.neck.zRot)>.14F);
        s.guard=1;
        rig.setupAnim(s);
        assertEquals(0,rig.neck.zRot,.0001);
        s.guard=0;
        s.boom=.4F;
        rig.setupAnim(s);
        assertEquals(0,rig.rump.zRot,.0001);
        s.boom=0;
        s.walkAnimationSpeed=.82F;
        rig.setupAnim(s);
        assertEquals(0,rig.neck.zRot,.0001);
    }
}
