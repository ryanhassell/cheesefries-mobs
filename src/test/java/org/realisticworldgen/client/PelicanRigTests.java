package org.realisticworldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PelicanRigTests {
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
    @Test void billReachesThroughSurface() {
        var m=new PelicanRenderer.Model(PelicanRenderer.Model.layer().bakeRoot());
        var s=new PelicanRenderer.State();
        s.afloat=1;
        m.setupAnim(s);
        float high=edge(1,1,m.body,m.breast,m.neck,m.head,m.bill);
        s.dip=1;
        m.setupAnim(s);
        float low=edge(1,1,m.body,m.breast,m.neck,m.head,m.bill);
        assertTrue(low-high>10&&low>20,"bill "+high+" "+low);
        assertTrue(m.pouch.xRot-m.bill.xRot>.29F);
    }
    @Test void wingTipsTrailTheShoulders() {
        var m=new PelicanRenderer.Model(PelicanRenderer.Model.layer().bakeRoot());
        var s=new PelicanRenderer.State();
        s.spread=1;
        s.ageInTicks=4;
        m.setupAnim(s);
        float up=edge(1,-1,m.body,m.wing_r,m.tip_r);
        s.ageInTicks=14;
        m.setupAnim(s);
        float down=edge(1,-1,m.body,m.wing_r,m.tip_r);
        assertTrue(up-down>12,"flight "+up+" "+down);
        assertTrue(edge(0,-1,m.body,m.wing_l,m.tip_l)>16);
        assertTrue(edge(2,1,m.body,m.leg_l,m.foot_l)>6);
    }
    @Test void feetPlantAndWingsClearTheBankWhileFolding() {
        var m=new PelicanRenderer.Model(PelicanRenderer.Model.layer().bakeRoot());
        var s=new PelicanRenderer.State();
        s.grounded=true;
        // The ground flag arrives before the .14 per tick spread decay has finished.
        for(int phase=0;phase<16;phase++) {
            s.phase=phase*net.minecraft.util.Mth.TWO_PI/16;
            float previous=1;
            for(int tick=0;tick<8;tick++) {
                float next=Math.max(0,previous-.14F);
                for(int frame=0;frame<4;frame++) {
                    s.spread=net.minecraft.util.Mth.lerp(frame*.25F,previous,next);
                    s.ageInTicks=80+tick+frame*.25F;
                    m.setupAnim(s);
                    assertTrue(edge(1,1,m.body,m.wing_r)<24);
                    assertTrue(edge(1,1,m.body,m.wing_l)<24);
                    assertEquals(24,edge(1,1,m.body,m.leg_r,m.foot_r),.001F);
                    assertEquals(24,edge(1,1,m.body,m.leg_l,m.foot_l),.001F);
                }
                previous=next;
            }
        }
    }

    @Test void groundedBrakeStillBeatsAndFoldsBackToRest() {
        var m=new PelicanRenderer.Model(PelicanRenderer.Model.layer().bakeRoot());
        var s=new PelicanRenderer.State();
        s.grounded=true;
        s.spread=1;
        s.ageInTicks=4;
        m.setupAnim(s);
        float up=edge(1,-1,m.body,m.wing_l,m.tip_l);
        s.ageInTicks=14;
        m.setupAnim(s);
        assertTrue(up-edge(1,-1,m.body,m.wing_l,m.tip_l)>10);
        assertTrue(edge(0,1,m.body,m.wing_r)>16);
        s.spread=.685F;
        m.setupAnim(s);
        assertTrue(edge(1,1,m.body,m.wing_l,m.tip_l)<24,"downstroke on the bank");
        s.spread=0;
        m.setupAnim(s);
        assertTrue(edge(0,1,m.body,m.wing_r)<6);
        assertEquals(24,edge(1,1,m.body,m.leg_l,m.foot_l),.001F);
    }

    @Test void swimmingFeetAlternate() {
        var m=new PelicanRenderer.Model(PelicanRenderer.Model.layer().bakeRoot());
        var s=new PelicanRenderer.State();
        s.afloat=1;
        s.ageInTicks=6;
        m.setupAnim(s);
        assertTrue(m.leg_r.xRot<m.leg_l.xRot);
        s.ageInTicks=19;
        m.setupAnim(s);
        assertTrue(m.leg_l.xRot<m.leg_r.xRot);
    }
}
