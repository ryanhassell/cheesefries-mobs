package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class JacanaRigTests {
    private static float edge(int axis,float sign,ModelPart... parts) {
        var stack=new PoseStack();
        for(int i=0;i<parts.length-1;i++)parts[i].translateAndRotate(stack);
        float[] max={-100};
        parts[parts.length-1].visit(stack,(pose,path,i,cube)->{
            for(var face:cube.polygons)for(var v:face.vertices()) {
                var p=pose.pose().transformPosition(new Vector3f(v.worldX(),v.worldY(),v.worldZ())).mul(16);
                max[0]=Math.max(max[0],sign*p.get(axis));
            }
        });
        return max[0];
    }
    @Test void lilyLandingWidensBothFeetWithoutChangingFlightOrShelter() {
        for(boolean chick:new boolean[]{false,true}) {
            var layer=chick?JacanaRenderer.Model.chick():JacanaRenderer.Model.layer();
            var m=new JacanaRenderer.Model(layer.bakeRoot());
            var s=new JacanaRenderer.State();
            s.grounded=true;
            m.setupAnim(s);
            float foot=m.foot_r.yRot,toe=m.outer_r.yRot,wing=chick?0:m.wing_l.zRot;
            s.splay=1;
            m.setupAnim(s);
            assertTrue(m.foot_r.yRot<foot-.2F&&m.outer_r.yRot<toe-.09F);
            assertEquals(-m.foot_r.yRot,m.foot_l.yRot,.001);
            assertEquals(-m.outer_r.yRot,m.outer_l.yRot,.001);
            assertEquals(24,edge(1,1,m.body),.25);
            if(!chick)assertTrue(m.wing_l.zRot>wing+.19F);
            s.carried=chick;
            s.shelter=chick?0:1;
            m.setupAnim(s);
            float tucked=m.foot_l.yRot;
            s.splay=0;
            m.setupAnim(s);
            assertEquals(tucked,m.foot_l.yRot,.0001);
            s.carried=false;
            s.shelter=0;
            s.grounded=false;
            s.spread=1;
            m.setupAnim(s);
            float airborne=m.foot_r.yRot;
            s.splay=1;
            m.setupAnim(s);
            assertEquals(airborne,m.foot_r.yRot,.0001);
        }
    }
    @Test void flightBeatsAndTrailsFeet() {
        var m=new JacanaRenderer.Model(JacanaRenderer.Model.layer().bakeRoot());
        var s=new JacanaRenderer.State();
        s.spread=1;
        s.ageInTicks=2;
        m.setupAnim(s);
        float up=edge(1,-1,m.body,m.wing_r,m.tip_r);
        assertEquals(-m.wing_r.zRot,m.wing_l.zRot,.01);
        s.ageInTicks=7;
        m.setupAnim(s);
        float down=edge(1,-1,m.body,m.wing_r,m.tip_r);
        assertTrue(up-down>6,"wing "+up+" "+down);
        assertTrue(edge(2,1,m.body,m.leg_r,m.foot_r)>6);
    }
    @Test void shelterHoldsWingsOpenOverSplayedToes() {
        var m=new JacanaRenderer.Model(JacanaRenderer.Model.layer().bakeRoot());
        var s=new JacanaRenderer.State();
        s.shelter=1;
        s.grounded=true;
        m.setupAnim(s);
        assertTrue(m.wing_l.zRot>.54&&m.wing_r.zRot<-.54);
        assertTrue(edge(0,1,m.body,m.leg_r,m.foot_r,m.outer_r)>4);
        assertEquals(24,edge(1,1,m.body),.25);
    }
    @Test void tuckedChickSwingsBothLegsAndResets() {
        var m=new JacanaRenderer.Model(JacanaRenderer.Model.layer().bakeRoot());
        var s=new JacanaRenderer.State();
        m=new JacanaRenderer.Model(JacanaRenderer.Model.chick().bakeRoot());
        s.carried=true;
        m.setupAnim(s);
        float a=m.leg_r.xRot,b=m.leg_l.xRot;
        s.ageInTicks=5;
        m.setupAnim(s);
        assertTrue(m.body.skipDraw&&!m.head.visible&&m.leg_l.visible);
        assertTrue(a-m.leg_r.xRot>.19F&&m.leg_l.xRot-b>.19F);
        s.carried=false;
        s.grounded=true;
        m.setupAnim(s);
        assertTrue(m.head.visible&&!m.body.skipDraw);
        assertEquals(24,edge(1,1,m.body),.25);
    }
}
